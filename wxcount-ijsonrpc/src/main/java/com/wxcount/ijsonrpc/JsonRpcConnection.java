/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

final class JsonRpcConnection {

  private final WebSocketSession session;
  private final JsonRpcCodec codec;
  private final AtomicLong idSequence = new AtomicLong(0);
  private final PendingRequests pending = new PendingRequests();
  private final ReentrantLock sendLock = new ReentrantLock();

  JsonRpcConnection(WebSocketSession session, JsonRpcCodec codec) {
    this.session = session;
    this.codec = codec;
  }

  PendingRequests pending() {
    return pending;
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
    sendLock.lock();
    try {
      session.sendMessage(new TextMessage(payload));
    } finally {
      sendLock.unlock();
    }
  }
}
