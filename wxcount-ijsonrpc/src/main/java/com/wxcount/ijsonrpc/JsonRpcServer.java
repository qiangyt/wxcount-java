/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BadRequestException;
import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.common.json.Jackson;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

@Slf4j
public class JsonRpcServer {

  static final Duration DEFAULT_PING_SILENCE = Duration.ofSeconds(30);

  static final Duration DEFAULT_CORRELATION_GRACE = Duration.ofMinutes(5);

  static final int MAX_CORRELATIONS = 10_000;

  private final JsonRpcCodec codec;
  private final JsonRpcServerHandler handler;
  private final Map<String, JsonRpcConnection> connections = new ConcurrentHashMap<>();
  private final long pingSilenceMs;
  private final Duration correlationGrace;
  private final ScheduledExecutorService pingScheduler;
  private final AtomicBoolean stopped = new AtomicBoolean(false);

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile BiConsumer<String, JsonRpcRequest> notifyListener;

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile LateResultListener lateResultHandler;

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile BiConsumer<String, CloseStatus> disconnectListener;

  public JsonRpcServer(Jackson jackson) {
    this(jackson, DEFAULT_PING_SILENCE);
  }

  public JsonRpcServer(Jackson jackson, Duration pingSilenceTimeout) {
    this(jackson, pingSilenceTimeout, DEFAULT_CORRELATION_GRACE);
  }

  JsonRpcServer(Jackson jackson, Duration pingSilenceTimeout, Duration correlationGrace) {
    this.codec = new JsonRpcCodec(jackson);
    this.handler = new JsonRpcServerHandler(this);
    if (pingSilenceTimeout == null
        || pingSilenceTimeout.isZero()
        || pingSilenceTimeout.isNegative()) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT,
          "pingSilenceTimeout must be positive: " + pingSilenceTimeout);
    }
    if (correlationGrace == null || correlationGrace.isNegative()) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT,
          "correlationGrace must not be null or negative: " + correlationGrace);
    }
    this.pingSilenceMs = pingSilenceTimeout.toMillis();
    this.correlationGrace = correlationGrace;
    this.pingScheduler =
        Executors.newSingleThreadScheduledExecutor(
            r -> {
              Thread t = new Thread(r, "ijsonrpc-server-ping");
              t.setDaemon(true);
              return t;
            });
  }

  JsonRpcCodec codec() {
    return codec;
  }

  BiConsumer<String, JsonRpcRequest> notifyListener() {
    return notifyListener;
  }

  LateResultListener lateResultHandler() {
    return lateResultHandler;
  }

  public JsonRpcServerHandler handler() {
    return handler;
  }

  public void onNotify(BiConsumer<String, JsonRpcRequest> listener) {
    this.notifyListener = listener;
  }

  public void setLateResultHandler(LateResultListener handler) {
    this.lateResultHandler = handler;
  }

  public void onDisconnect(BiConsumer<String, CloseStatus> listener) {
    this.disconnectListener = listener;
  }

  public void registerConnection(String connectionKey, WebSocketSession session) {
    if (stopped.get()) {
      throw new InternalErrorException(
          SystemErrorCode.ILLEGAL_STATE, "server shut down; new connections are rejected");
    }
    session.getAttributes().put(JsonRpcServerHandler.ATTR_CONNECTION_KEY, connectionKey);
    JsonRpcConnection conn = new JsonRpcConnection(this, connectionKey, session, codec);
    JsonRpcConnection superseded = connections.put(connectionKey, conn);
    if (superseded != null) {
      superseded.cancelPingDeadline();
      superseded
          .pending()
          .failAll(new JsonRpcException(IjsonrpcErrorCode.CONNECTION_FAILED, "superseded"));
      superseded.closeQuietly(CloseStatus.GOING_AWAY);
      log.warn("[ijsonrpc-server] superseded old connection, key={}", connectionKey);
    }
    conn.touchPingDeadline(pingScheduler, pingSilenceMs);
    log.info("[ijsonrpc-server] connection registered, key={}", connectionKey);
  }

  void handlePing(String key, WebSocketSession session) {
    JsonRpcConnection conn = connections.get(key);
    if (conn == null || !conn.ownsSession(session)) {
      if (log.isDebugEnabled()) {
        log.debug("[ijsonrpc-server] ping of unknown/superseded connection ignored, key={}", key);
      }
      return;
    }
    conn.touchPingDeadline(pingScheduler, pingSilenceMs);
    try {
      conn.sendNotify("_pong", null);
      if (log.isDebugEnabled()) {
        log.debug("[ijsonrpc-server] ping answered with pong, key={}", key);
      }
    } catch (Exception e) {
      log.warn("[ijsonrpc-server] pong send failed, key={}, err={}", key, e);
    }
  }

  boolean ownsConnection(String key, WebSocketSession session) {
    JsonRpcConnection conn = connections.get(key);
    return conn != null && conn.ownsSession(session);
  }

  void handleResponse(String key, WebSocketSession session, JsonRpcResponse response) {
    JsonRpcConnection conn = connections.get(key);
    boolean ownsSession = conn != null && conn.ownsSession(session);
    if (ownsSession && conn.pending().complete(response)) {
      if (response.id() != null) {
        conn.correlations().remove(response.id());
      }
      return;
    }
    String correlation =
        ownsSession && response.id() != null ? conn.correlations().remove(response.id()) : null;
    notifyLateResult(key, correlation, response);
  }

  private void notifyLateResult(String key, String correlation, JsonRpcResponse response) {
    LateResultListener listener = lateResultHandler;
    if (listener == null) {
      if (log.isDebugEnabled()) {
        log.debug(
            "[ijsonrpc-server] unmatched response dropped (no lateResultHandler), key={}, id={}",
            key,
            response.id());
      }
      return;
    }
    if (log.isDebugEnabled()) {
      log.debug(
          "[ijsonrpc-server] unmatched response routed, key={}, id={}, correlation={}",
          key,
          response.id(),
          correlation);
    }
    try {
      listener.onLateResult(key, correlation, response);
    } catch (Exception e) {
      log.warn(
          "[ijsonrpc-server] lateResult listener failed, key={}, id={}, correlation={}, err={}",
          key,
          response.id(),
          correlation,
          e);
    }
  }

  void handleDisconnect(String key, WebSocketSession session, CloseStatus status) {
    JsonRpcConnection conn = connections.get(key);
    if (conn == null) {
      if (log.isDebugEnabled()) {
        log.debug("[ijsonrpc-server] close of unknown connection, key={}", key);
      }
      return;
    }
    if (!conn.ownsSession(session)) {
      if (log.isDebugEnabled()) {
        log.debug(
            "[ijsonrpc-server] close of superseded connection ignored, key={}, sessionId={}",
            key,
            session.getId());
      }
      return;
    }
    connections.remove(key, conn);
    conn.cancelPingDeadline();
    conn.pending()
        .failAll(new JsonRpcException(IjsonrpcErrorCode.CONNECTION_FAILED, "disconnected"));
    log.info("[ijsonrpc-server] connection closed, key={}, status={}", key, status);
    notifyDisconnect(key, status);
  }

  private void notifyDisconnect(String key, CloseStatus status) {
    BiConsumer<String, CloseStatus> listener = disconnectListener;
    if (listener == null) {
      return;
    }
    try {
      listener.accept(key, status);
    } catch (Exception e) {
      log.warn(
          "[ijsonrpc-server] disconnect listener failed, key={}, status={}, err={}",
          key,
          status,
          e);
    }
  }

  public void sendResultAck(String connectionKey, String ackId) {
    JsonRpcConnection conn = connections.get(connectionKey);
    if (conn == null) {
      log.warn(
          "[ijsonrpc-server] result-ack dropped (no connection), key={}, ackId={}",
          connectionKey,
          ackId);
      return;
    }
    try {
      conn.sendNotify("_ack", Map.of("ackId", ackId));
      if (log.isDebugEnabled()) {
        log.debug("[ijsonrpc-server] result-ack sent, key={}, ackId={}", connectionKey, ackId);
      }
    } catch (Exception e) {
      log.warn(
          "[ijsonrpc-server] result-ack send failed, key={}, ackId={}, err={}",
          connectionKey,
          ackId,
          e);
    }
  }

  public CompletableFuture<JsonRpcResponse> invoke(
      String connectionKey, String method, Object params, Duration timeout) {
    return invoke(connectionKey, method, params, timeout, null);
  }

  public CompletableFuture<JsonRpcResponse> invoke(
      String connectionKey, String method, Object params, Duration timeout, String correlation) {
    if (connectionKey == null || connectionKey.isBlank()) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT, "connectionKey must not be blank");
    }
    if (method == null || method.isBlank()) {
      throw new BadRequestException(SystemErrorCode.INVALID_ARGUMENT, "method must not be blank");
    }
    if (timeout == null || timeout.isZero() || timeout.isNegative()) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT, "timeout must be positive: " + timeout);
    }
    JsonRpcConnection conn = connections.get(connectionKey);
    if (conn == null) {
      CompletableFuture<JsonRpcResponse> failed = new CompletableFuture<>();
      failed.completeExceptionally(
          new JsonRpcException(IjsonrpcErrorCode.NO_CONNECTION, "no connection: " + connectionKey));
      return failed;
    }
    long id = conn.nextId();
    CompletableFuture<JsonRpcResponse> future = conn.pending().register(id);
    if (correlation != null) {
      registerCorrelation(conn, connectionKey, method, id, correlation, timeout);
    }

    ScheduledFuture<?> timeoutTask =
        pingScheduler.schedule(
            () -> {
              boolean failed =
                  conn.pending()
                      .fail(
                          id,
                          new JsonRpcException(
                              IjsonrpcErrorCode.INVOKE_TIMEOUT, "invoke timeout: " + method));
              if (failed) {
                log.warn(
                    "[ijsonrpc-server] invoke timeout, key={}, method={}, id={}",
                    connectionKey,
                    method,
                    id);
              }
            },
            timeout.toMillis(),
            TimeUnit.MILLISECONDS);
    future.whenComplete((r, e) -> timeoutTask.cancel(false));
    try {
      conn.sendCall(method, params, id);
      if (log.isDebugEnabled()) {
        log.debug(
            "[ijsonrpc-server] invoke sent, key={}, method={}, id={}", connectionKey, method, id);
      }
    } catch (Exception e) {
      conn.pending()
          .fail(id, new JsonRpcException(IjsonrpcErrorCode.CONNECTION_FAILED, "send failed", e));
      conn.correlations().remove(id);
      log.warn(
          "[ijsonrpc-server] invoke send failed, key={}, method={}, id={}",
          connectionKey,
          method,
          id,
          e);
    }
    return future;
  }

  private void registerCorrelation(
      JsonRpcConnection conn,
      String connectionKey,
      String method,
      long id,
      String correlation,
      Duration timeout) {
    if (conn.correlations().size() >= MAX_CORRELATIONS) {
      log.warn(
          "[ijsonrpc-server] correlation registry full ({}), correlation not registered, key={}, method={}, id={}",
          MAX_CORRELATIONS,
          connectionKey,
          method,
          id);
      return;
    }
    conn.correlations().put(id, correlation);
    long expiryMs = timeout.toMillis() + correlationGrace.toMillis();
    pingScheduler.schedule(
        () -> conn.correlations().remove(id, correlation), expiryMs, TimeUnit.MILLISECONDS);
  }

  public void shutdown() {
    if (!stopped.compareAndSet(false, true)) {
      return;
    }
    for (String key : List.copyOf(connections.keySet())) {
      JsonRpcConnection conn = connections.get(key);
      if (conn != null) {
        conn.disconnect(CloseStatus.GOING_AWAY);
      }
    }
    pingScheduler.shutdownNow();
    log.info("[ijsonrpc-server] server shut down");
  }
}
