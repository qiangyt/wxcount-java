/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.WebSocketClient;

final class ScriptedWebSocketClient implements WebSocketClient {

  private final Queue<CompletableFuture<WebSocketSession>> script = new ConcurrentLinkedQueue<>();
  final AtomicInteger executeCount = new AtomicInteger();
  final List<URI> executedUris = new CopyOnWriteArrayList<>();
  final List<String> executedAuthorizations = new CopyOnWriteArrayList<>();

  CompletableFuture<WebSocketSession> enqueue(CompletableFuture<WebSocketSession> result) {
    script.add(result);
    return result;
  }

  static CompletableFuture<WebSocketSession> failedFuture() {
    return CompletableFuture.failedFuture(new IOException("unreachable"));
  }

  void awaitExecute(int expected) throws InterruptedException {
    long deadline = System.currentTimeMillis() + 5_000;
    while (executeCount.get() < expected) {
      if (System.currentTimeMillis() > deadline) {
        throw new AssertionError("expected " + expected + " handshakes, got " + executeCount.get());
      }
      Thread.sleep(5);
    }
  }

  @Override
  public CompletableFuture<WebSocketSession> execute(
      WebSocketHandler handler, WebSocketHttpHeaders headers, URI uri) {
    executeCount.incrementAndGet();
    executedUris.add(uri);
    executedAuthorizations.add(headers.getFirst("Authorization"));
    CompletableFuture<WebSocketSession> next = script.poll();
    return next != null ? next : new CompletableFuture<>();
  }

  @Override
  public CompletableFuture<WebSocketSession> execute(
      WebSocketHandler handler, String uriTemplate, Object... uriVariables) {
    throw new UnsupportedOperationException("client only uses the headers+URI overload");
  }
}
