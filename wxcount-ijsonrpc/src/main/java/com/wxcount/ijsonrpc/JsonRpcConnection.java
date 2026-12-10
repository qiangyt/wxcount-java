/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

@Slf4j
final class JsonRpcConnection {

  private final WebSocketSession session;
  private final JsonRpcCodec codec;
  private final AtomicLong idSequence = new AtomicLong(0);
  private final PendingRequests pending = new PendingRequests();
  private final Map<Long, String> correlations = new ConcurrentHashMap<>();
  private final ReentrantLock sendLock = new ReentrantLock();

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile ScheduledFuture<?> pingDeadline;

  JsonRpcConnection(WebSocketSession session, JsonRpcCodec codec) {
    this.session = session;
    this.codec = codec;
  }

  PendingRequests pending() {
    return pending;
  }

  Map<Long, String> correlations() {
    return correlations;
  }

  long nextId() {
    return idSequence.incrementAndGet();
  }

  @SuppressWarnings("PMD.CompareObjectsWithEquals")
  boolean ownsSession(WebSocketSession eventSession) {
    return session == eventSession;
  }

  void sendCall(String method, Object params, long id) throws IOException {
    String payload = codec.encodeRequest(JsonRpcRequest.call(method, params, id));
    send(payload);
  }

  void sendNotify(String method, Object params) throws IOException {
    send(codec.encodeRequest(JsonRpcRequest.notify(method, params)));
  }

  private void send(String payload) throws IOException {
    sendLock.lock();
    try {
      session.sendMessage(new TextMessage(payload));
    } finally {
      sendLock.unlock();
    }
  }

  void touchPingDeadline(ScheduledExecutorService scheduler, long silenceMs) {
    ScheduledFuture<?> stale = this.pingDeadline;
    if (stale != null) {
      stale.cancel(false);
    }
    this.pingDeadline =
        scheduler.schedule(this::closeOnPingSilence, silenceMs, TimeUnit.MILLISECONDS);
  }

  void cancelPingDeadline() {
    ScheduledFuture<?> stale = this.pingDeadline;
    if (stale != null) {
      stale.cancel(false);
    }
  }

  @SuppressWarnings("PMD.CloseResource")
  private void closeOnPingSilence() {
    try {
      if (session.isOpen()) {
        log.warn(
            "[ijsonrpc-server] ping silence timeout, closing session, sessionId={}",
            session.getId());
        session.close(CloseStatus.GOING_AWAY);
      }
    } catch (Exception e) {
      log.warn(
          "[ijsonrpc-server] ping-silence close failed, sessionId={}, err={}", session.getId(), e);
    }
  }
}
