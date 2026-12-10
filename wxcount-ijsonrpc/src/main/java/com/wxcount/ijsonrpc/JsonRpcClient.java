/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.common.json.Jackson;
import java.net.URI;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.WebSocketClient;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;

@SuppressWarnings("PMD.CouplingBetweenObjects")
@Slf4j
public class JsonRpcClient {

  static final long DEFAULT_CONNECT_TIMEOUT_MS = 10_000;

  private final JsonRpcCodec codec;
  private final JsonRpcDispatcher dispatcher;
  private final Executor executor;
  private final ReconnectPolicy reconnectPolicy;
  private final PingPolicy pingPolicy;
  private final WebSocketClient webSocketClient;
  private final long connectTimeoutMs;
  private final ScheduledExecutorService scheduler;
  private final AtomicBoolean connectInFlight = new AtomicBoolean();
  private final AtomicInteger reconnectAttempt = new AtomicInteger();
  private final AtomicBoolean stopped = new AtomicBoolean();
  private final ReentrantLock sessionLock = new ReentrantLock();

  private final ReentrantLock sendLock = new ReentrantLock();

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile Consumer<String> ackListener;

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile Runnable connectedListener;

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile WebSocketSession session;

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile ScheduledFuture<?> reconnectTask;

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile ScheduledFuture<?> pingTask;

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile long lastPongAt;

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile URI lastUri;

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile String lastAuthorizationHeader;

  public JsonRpcClient(Jackson jackson, JsonRpcDispatcher dispatcher, Executor executor) {
    this(jackson, dispatcher, executor, ReconnectPolicy.DEFAULT);
  }

  public JsonRpcClient(
      Jackson jackson, JsonRpcDispatcher dispatcher, Executor executor, ReconnectPolicy policy) {
    this(jackson, dispatcher, executor, policy, PingPolicy.DEFAULT);
  }

  public JsonRpcClient(
      Jackson jackson,
      JsonRpcDispatcher dispatcher,
      Executor executor,
      ReconnectPolicy policy,
      PingPolicy pingPolicy) {
    this(
        jackson,
        dispatcher,
        executor,
        policy,
        pingPolicy,
        new StandardWebSocketClient(),
        DEFAULT_CONNECT_TIMEOUT_MS);
  }

  JsonRpcClient(
      Jackson jackson,
      JsonRpcDispatcher dispatcher,
      Executor executor,
      ReconnectPolicy policy,
      PingPolicy pingPolicy,
      WebSocketClient webSocketClient,
      long connectTimeoutMs) {
    this.codec = new JsonRpcCodec(jackson);
    this.dispatcher = dispatcher;
    this.executor = executor;
    this.reconnectPolicy = policy;
    this.pingPolicy = pingPolicy;
    this.webSocketClient = webSocketClient;
    this.connectTimeoutMs = connectTimeoutMs;
    this.scheduler =
        Executors.newSingleThreadScheduledExecutor(
            r -> {
              Thread t = new Thread(r, "ijsonrpc-client-scheduler");
              t.setDaemon(true);
              return t;
            });
  }

  public void onAck(Consumer<String> listener) {
    this.ackListener = listener;
  }

  public void onConnected(Runnable listener) {
    this.connectedListener = listener;
  }

  public void connect(URI uri, String authorizationHeader) {
    if (stopped.get()) {
      throw new InternalErrorException(SystemErrorCode.ILLEGAL_STATE, "client already shut down");
    }
    this.lastUri = uri;
    this.lastAuthorizationHeader = authorizationHeader;
    if (!connectInFlight.compareAndSet(false, true)) {
      if (log.isDebugEnabled()) {
        log.debug("[ijsonrpc-client] connect already in flight, skip, uri={}", uri);
      }
      return;
    }

    boolean casReleased = false;
    try {
      casReleased = establish(uri, authorizationHeader);
    } finally {
      if (!casReleased) {
        connectInFlight.set(false);
      }
    }
  }

  @SuppressWarnings("PMD.CloseResource")
  private boolean establish(URI uri, String authorizationHeader) {
    if (isConnected()) {

      if (log.isDebugEnabled()) {
        log.debug("[ijsonrpc-client] already connected, skip connect, uri={}", uri);
      }
      return false;
    }
    try {
      WebSocketSession established = awaitHandshake(executeHandshake(uri, authorizationHeader));
      return adoptEstablished(established, uri);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      log.warn("[ijsonrpc-client] connect interrupted, will retry, uri={}", uri);
    } catch (TimeoutException e) {
      log.warn(
          "[ijsonrpc-client] handshake timeout ({}ms), will retry, uri={}", connectTimeoutMs, uri);
    } catch (Exception e) {

      log.warn("[ijsonrpc-client] connect failed, will retry, uri={}, err={}", uri, e);
    }
    scheduleReconnectAfterReleasingCas();
    return true;
  }

  private boolean isConnected() {
    WebSocketSession current = this.session;
    return current != null && current.isOpen();
  }

  private CompletableFuture<WebSocketSession> executeHandshake(
      URI uri, String authorizationHeader) {
    WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
    headers.add("Authorization", authorizationHeader);
    JsonRpcClientHandler handler = new JsonRpcClientHandler(this, executor);
    return webSocketClient.execute(handler, headers, uri);
  }

  private WebSocketSession awaitHandshake(CompletableFuture<WebSocketSession> handshake)
      throws InterruptedException, TimeoutException, ExecutionException {
    try {
      return handshake.get(connectTimeoutMs, TimeUnit.MILLISECONDS);
    } catch (InterruptedException | TimeoutException e) {
      handshake.cancel(true);
      throw e;
    }
  }

  @SuppressWarnings("PMD.CloseResource")
  private boolean adoptEstablished(WebSocketSession established, URI uri) {
    boolean stoppedNow;
    boolean sessionAlreadyClosed;
    sessionLock.lock();
    try {

      stoppedNow = stopped.get();
      sessionAlreadyClosed = !stoppedNow && !established.isOpen();
      if (!stoppedNow && !sessionAlreadyClosed) {
        this.session = established;

        reconnectAttempt.set(0);
        cancelPendingReconnect();
      }
    } finally {
      sessionLock.unlock();
    }
    if (stoppedNow) {
      log.info("[ijsonrpc-client] handshake completed after shutdown, discarding, uri={}", uri);
      closeQuietly(established);
      return false;
    }
    if (sessionAlreadyClosed) {
      log.info(
          "[ijsonrpc-client] handshake completed but session already closed, will retry, uri={}",
          uri);
      scheduleReconnectAfterReleasingCas();
      return true;
    }
    this.lastPongAt = System.nanoTime();
    startPingLoop();
    log.info("[ijsonrpc-client] connected, uri={}", uri);

    connectInFlight.set(false);
    Runnable listener = connectedListener;
    if (listener != null) {
      try {
        listener.run();
      } catch (RuntimeException e) {

        log.warn("[ijsonrpc-client] onConnected listener threw, connection kept, err={}", e);
      }
    }
    return true;
  }

  private void scheduleReconnectAfterReleasingCas() {
    connectInFlight.set(false);
    scheduleReconnect();
  }

  @SuppressWarnings({"PMD.CloseResource", "PMD.NullAssignment"})
  public void shutdown() {
    if (!stopped.compareAndSet(false, true)) {
      return;
    }
    ScheduledFuture<?> ping = this.pingTask;
    if (ping != null) {
      ping.cancel(false);
    }
    cancelPendingReconnect();
    WebSocketSession current;
    sessionLock.lock();
    try {
      current = this.session;
      this.session = null;
    } finally {
      sessionLock.unlock();
    }
    if (current != null) {
      log.info("[ijsonrpc-client] shutting down, closing session, sessionId={}", current.getId());
      closeQuietly(current);
    }
    scheduler.shutdownNow();
    log.info("[ijsonrpc-client] client shut down");
  }

  void handleConnectionClosed(WebSocketSession closedSession, CloseStatus status) {
    log.info(
        "[ijsonrpc-client] connection closed, status={}, sessionId={}",
        status,
        closedSession.getId());
    handleDisconnect(closedSession);
  }

  void handleTransportError(WebSocketSession erroredSession, Throwable error) {
    log.warn(
        "[ijsonrpc-client] transport error, sessionId={}, err={}", erroredSession.getId(), error);
    handleDisconnect(erroredSession);
  }

  @SuppressWarnings({"PMD.CompareObjectsWithEquals", "PMD.NullAssignment"})
  private void handleDisconnect(WebSocketSession deadSession) {
    sessionLock.lock();
    try {
      if (this.session != deadSession) {
        if (log.isDebugEnabled()) {
          log.debug(
              "[ijsonrpc-client] disconnect of superseded/unadopted session ignored, sessionId={}",
              deadSession.getId());
        }
        return;
      }
      this.session = null;
    } finally {
      sessionLock.unlock();
    }
    URI uri = this.lastUri;
    log.info("[ijsonrpc-client] connection lost, reconnect scheduled, uri={}", uri);
    scheduleReconnect();
  }

  private void cancelPendingReconnect() {
    ScheduledFuture<?> pending = this.reconnectTask;
    if (pending != null) {

      pending.cancel(false);
      if (log.isDebugEnabled()) {
        log.debug("[ijsonrpc-client] pending reconnect task cancelled (connected)");
      }
    }
  }

  private void scheduleReconnect() {
    if (stopped.get()) {
      if (log.isDebugEnabled()) {
        log.debug("[ijsonrpc-client] reconnect not scheduled (client shut down)");
      }
      return;
    }
    int attempt = reconnectAttempt.incrementAndGet();
    long backoffMs = reconnectPolicy.backoffFor(attempt);
    ScheduledFuture<?> stale = this.reconnectTask;
    if (stale != null) {
      stale.cancel(false);
    }
    log.info("[ijsonrpc-client] reconnect scheduled, attempt={}, backoffMs={}", attempt, backoffMs);
    this.reconnectTask =
        scheduler.schedule(
            () -> connect(this.lastUri, this.lastAuthorizationHeader),
            backoffMs,
            TimeUnit.MILLISECONDS);
  }

  private void startPingLoop() {
    if (this.pingTask != null) {
      return;
    }
    try {
      this.pingTask =
          scheduler.scheduleWithFixedDelay(
              this::pingTick,
              pingPolicy.pingIntervalMs(),
              pingPolicy.pingIntervalMs(),
              TimeUnit.MILLISECONDS);
      log.info(
          "[ijsonrpc-client] ping loop started, intervalMs={}, pongTimeoutMs={}",
          pingPolicy.pingIntervalMs(),
          pingPolicy.pongTimeoutMs());
    } catch (RejectedExecutionException e) {

      if (log.isDebugEnabled()) {
        log.debug("[ijsonrpc-client] ping loop not started (scheduler stopped)");
      }
    }
  }

  @SuppressWarnings("PMD.CloseResource")
  private void pingTick() {
    if (stopped.get()) {
      return;
    }
    WebSocketSession current = this.session;
    if (current == null) {
      return;
    }
    if (!current.isOpen()) {

      log.info(
          "[ijsonrpc-client] adopted session is closed, finalizing as disconnect, sessionId={}",
          current.getId());
      handleDisconnect(current);
      return;
    }
    long silentNanos = System.nanoTime() - lastPongAt;
    if (silentNanos > TimeUnit.MILLISECONDS.toNanos(pingPolicy.pongTimeoutMs())) {
      log.warn(
          "[ijsonrpc-client] pong timeout ({}ms without pong), closing dead session and reconnecting, sessionId={}",
          TimeUnit.NANOSECONDS.toMillis(silentNanos),
          current.getId());
      closeQuietly(current);
      handleDisconnect(current);
      return;
    }
    notify("_ping", null);
  }

  @SuppressWarnings("PMD.CloseResource")
  private void closeQuietly(WebSocketSession current) {
    try {
      current.close(CloseStatus.GOING_AWAY);
    } catch (Exception e) {
      log.warn("[ijsonrpc-client] session close failed, sessionId={}, err={}", current.getId(), e);
    }
  }

  @SuppressWarnings("PMD.CloseResource")
  public void notify(String method, Object params) {
    WebSocketSession current = this.session;
    if (current == null || !current.isOpen()) {
      log.warn("[ijsonrpc-client] notify dropped (not connected), method={}", method);
      return;
    }
    String payload = codec.encodeRequest(JsonRpcRequest.notify(method, params));
    sendLock.lock();
    try {
      current.sendMessage(new TextMessage(payload));
    } catch (Exception e) {
      log.warn("[ijsonrpc-client] notify send failed, method={}, err={}", method, e);
    } finally {
      sendLock.unlock();
    }
  }

  void handleIncoming(WebSocketSession session, String payload) {
    try {
      if (codec.isResponse(payload)) {

        log.warn(
            "[ijsonrpc-client] response-shaped message dropped (client sends notifies only), length={}",
            payload.length());
        return;
      }
      JsonRpcRequest request = codec.decodeRequest(payload);
      if (request.isNotification()) {
        handleNotify(session, request);
      } else {
        handleCall(session, request);
      }
    } catch (Exception e) {

      log.warn(
          "[ijsonrpc-client] inbound message failed, length={}, err={}",
          payload.length(),
          JsonRpcServerHandler.summarize(e));
    }
  }

  private void handleCall(WebSocketSession session, JsonRpcRequest request) {
    if (log.isDebugEnabled()) {
      log.debug(
          "[ijsonrpc-client] reverse call received, method={}, id={}",
          request.method(),
          request.id());
    }
    dispatcher
        .dispatchAsync(request)
        .whenComplete(
            (response, ignored) -> {
              try {
                String payload = codec.encodeResponse(response);
                sendLock.lock();
                try {
                  session.sendMessage(new TextMessage(payload));
                  if (log.isDebugEnabled()) {
                    log.debug(
                        "[ijsonrpc-client] response sent, method={}, id={}",
                        request.method(),
                        request.id());
                  }
                } finally {
                  sendLock.unlock();
                }
              } catch (Exception e) {
                log.warn(
                    "[ijsonrpc-client] response writeback failed, method={}, id={}, err={}",
                    request.method(),
                    request.id(),
                    e);
              }
            });
  }

  private void handleNotify(WebSocketSession session, JsonRpcRequest request) {
    if ("_ack".equals(request.method())) {
      handleAck(request);
      return;
    }
    if ("_pong".equals(request.method())) {
      refreshPongOnSameSession(session);
      return;
    }
    if (log.isDebugEnabled()) {
      log.debug("[ijsonrpc-client] notify ignored, method={}", request.method());
    }
  }

  @SuppressWarnings("PMD.CompareObjectsWithEquals")
  private void refreshPongOnSameSession(WebSocketSession session) {
    if (session == this.session) {
      this.lastPongAt = System.nanoTime();
      if (log.isDebugEnabled()) {
        log.debug("[ijsonrpc-client] pong received, liveness refreshed");
      }
    } else {
      if (log.isDebugEnabled()) {
        log.debug(
            "[ijsonrpc-client] stale pong from superseded/unadopted session ignored, sessionId={}",
            session.getId());
      }
    }
  }

  private void handleAck(JsonRpcRequest request) {
    Object raw = request.params() instanceof Map<?, ?> m ? m.get("ackId") : null;
    String ackId = stringifyAckId(raw);
    Consumer<String> listener = ackListener;
    if (ackId != null && listener != null) {
      listener.accept(ackId);
      if (log.isDebugEnabled()) {
        log.debug("[ijsonrpc-client] ack received, ackId={}", ackId);
      }
    } else {
      log.warn("[ijsonrpc-client] ack ignored (no ackId or no listener), ackId={}", raw);
    }
  }

  private static String stringifyAckId(Object raw) {
    if (raw instanceof String s) {
      return s;
    }
    if (raw instanceof Number n) {
      return n.toString();
    }
    return null;
  }
}
