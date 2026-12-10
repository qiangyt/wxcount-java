/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.json.Jackson;
import java.net.URI;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.WebSocketClient;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;

@Slf4j
public class JsonRpcClient {

  static final long DEFAULT_CONNECT_TIMEOUT_MS = 10_000;

  private final JsonRpcCodec codec;
  private final JsonRpcDispatcher dispatcher;
  private final Executor executor;
  private final ReconnectPolicy reconnectPolicy;
  private final WebSocketClient webSocketClient;
  private final long connectTimeoutMs;
  private final ScheduledExecutorService reconnectScheduler;
  private final AtomicBoolean connectInFlight = new AtomicBoolean();
  private final AtomicInteger reconnectAttempt = new AtomicInteger();

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile Consumer<Long> ackListener;

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile Runnable connectedListener;

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile WebSocketSession session;

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile ScheduledFuture<?> reconnectTask;

  public JsonRpcClient(Jackson jackson, JsonRpcDispatcher dispatcher, Executor executor) {
    this(jackson, dispatcher, executor, ReconnectPolicy.DEFAULT);
  }

  public JsonRpcClient(
      Jackson jackson, JsonRpcDispatcher dispatcher, Executor executor, ReconnectPolicy policy) {
    this(
        jackson,
        dispatcher,
        executor,
        policy,
        new StandardWebSocketClient(),
        DEFAULT_CONNECT_TIMEOUT_MS);
  }

  JsonRpcClient(
      Jackson jackson,
      JsonRpcDispatcher dispatcher,
      Executor executor,
      ReconnectPolicy policy,
      WebSocketClient webSocketClient,
      long connectTimeoutMs) {
    this.codec = new JsonRpcCodec(jackson);
    this.dispatcher = dispatcher;
    this.executor = executor;
    this.reconnectPolicy = policy;
    this.webSocketClient = webSocketClient;
    this.connectTimeoutMs = connectTimeoutMs;
    this.reconnectScheduler =
        Executors.newSingleThreadScheduledExecutor(
            r -> {
              Thread t = new Thread(r, "ijsonrpc-reconnect");
              t.setDaemon(true);
              return t;
            });
  }

  public void onAck(Consumer<Long> listener) {
    this.ackListener = listener;
  }

  public void onConnected(Runnable listener) {
    this.connectedListener = listener;
  }

  @SuppressWarnings("PMD.CloseResource")
  public void connect(URI uri, String authorizationHeader) {
    if (!connectInFlight.compareAndSet(false, true)) {
      log.debug("[ijsonrpc-client] connect already in flight, skip, uri={}", uri);
      return;
    }
    try {
      WebSocketSession current = this.session;
      if (current != null && current.isOpen()) {

        log.debug("[ijsonrpc-client] already connected, skip connect, uri={}", uri);
        return;
      }
      WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
      headers.add("Authorization", authorizationHeader);
      JsonRpcClientHandler handler = new JsonRpcClientHandler(this, executor);
      CompletableFuture<WebSocketSession> handshake = null;
      try {
        handshake = webSocketClient.execute(handler, headers, uri);
        WebSocketSession established = handshake.get(connectTimeoutMs, TimeUnit.MILLISECONDS);
        this.session = established;
        reconnectAttempt.set(0);
        cancelPendingReconnect();
        log.info("[ijsonrpc-client] connected, uri={}", uri);
        Runnable listener = connectedListener;
        if (listener != null) {
          listener.run();
        }
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        cancelInFlightHandshake(handshake);
        log.warn("[ijsonrpc-client] connect interrupted, will retry, uri={}", uri);
        scheduleReconnect(uri, authorizationHeader);
      } catch (TimeoutException e) {
        cancelInFlightHandshake(handshake);
        log.warn(
            "[ijsonrpc-client] handshake timeout ({}ms), will retry, uri={}",
            connectTimeoutMs,
            uri);
        scheduleReconnect(uri, authorizationHeader);
      } catch (Exception e) {

        log.warn("[ijsonrpc-client] connect failed, will retry, uri={}, err={}", uri, e);
        scheduleReconnect(uri, authorizationHeader);
      }
    } finally {
      connectInFlight.set(false);
    }
  }

  private void cancelInFlightHandshake(CompletableFuture<WebSocketSession> handshake) {
    if (handshake != null) {
      handshake.cancel(true);
    }
  }

  private void cancelPendingReconnect() {
    ScheduledFuture<?> pending = this.reconnectTask;
    if (pending != null) {

      pending.cancel(false);
      log.debug("[ijsonrpc-client] pending reconnect task cancelled (connected)");
    }
  }

  private void scheduleReconnect(URI uri, String authorizationHeader) {
    int attempt = reconnectAttempt.incrementAndGet();
    long backoffMs = reconnectPolicy.backoffFor(attempt);
    ScheduledFuture<?> stale = this.reconnectTask;
    if (stale != null) {
      stale.cancel(false);
    }
    log.info(
        "[ijsonrpc-client] reconnect scheduled, uri={}, attempt={}, backoffMs={}",
        uri,
        attempt,
        backoffMs);
    this.reconnectTask =
        reconnectScheduler.schedule(
            () -> connect(uri, authorizationHeader), backoffMs, TimeUnit.MILLISECONDS);
  }

  @SuppressWarnings("PMD.CloseResource")
  public void notify(String method, Object params) {
    WebSocketSession current = this.session;
    if (current == null || !current.isOpen()) {
      log.warn("[ijsonrpc-client] notify dropped (not connected), method={}", method);
      return;
    }
    try {
      current.sendMessage(
          new TextMessage(codec.encodeRequest(JsonRpcRequest.notify(method, params))));
    } catch (Exception e) {
      log.warn("[ijsonrpc-client] notify send failed, method={}, err={}", method, e);
    }
  }

  void handleIncoming(WebSocketSession session, String payload) {
    try {
      if (codec.isResponse(payload)) {

        log.warn(
            "[ijsonrpc-client] response-shaped message dropped (client sends notifies only), payload=<{}>",
            abbreviate(payload));
        return;
      }
      JsonRpcRequest request = codec.decodeRequest(payload);
      if (request.isNotification()) {
        handleNotify(request);
      } else {
        handleCall(session, request);
      }
    } catch (Exception e) {
      log.warn(
          "[ijsonrpc-client] inbound message failed, payload=<{}>, err={}", abbreviate(payload), e);
    }
  }

  private static String abbreviate(String payload) {
    return payload.length() <= 200
        ? payload
        : payload.substring(0, 200) + "...(" + payload.length() + " chars)";
  }

  private void handleCall(WebSocketSession session, JsonRpcRequest request) {
    log.debug(
        "[ijsonrpc-client] reverse call received, method={}, id={}",
        request.method(),
        request.id());
    JsonRpcResponse response = dispatcher.dispatch(request);
    try {
      session.sendMessage(new TextMessage(codec.encodeResponse(response)));
      log.debug(
          "[ijsonrpc-client] response sent, method={}, id={}", request.method(), request.id());
    } catch (Exception e) {
      log.warn(
          "[ijsonrpc-client] response send failed, method={}, id={}, err={}",
          request.method(),
          request.id(),
          e);
    }
  }

  private void handleNotify(JsonRpcRequest request) {
    if ("_ack".equals(request.method())) {
      handleAck(request);
      return;
    }
    log.debug("[ijsonrpc-client] notify ignored, method={}", request.method());
  }

  private void handleAck(JsonRpcRequest request) {
    Object ackId = request.params() instanceof Map<?, ?> m ? m.get("ackId") : null;
    Consumer<Long> listener = ackListener;
    if (ackId instanceof Number n && listener != null) {
      listener.accept(n.longValue());
      log.debug("[ijsonrpc-client] ack received, ackId={}", n.longValue());
    } else {
      log.warn("[ijsonrpc-client] ack ignored (no ackId or no listener), ackId={}", ackId);
    }
  }
}
