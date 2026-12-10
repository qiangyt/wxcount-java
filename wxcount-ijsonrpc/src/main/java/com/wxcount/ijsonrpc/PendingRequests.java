/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class PendingRequests {

  private final Map<Long, CompletableFuture<JsonRpcResponse>> byId = new ConcurrentHashMap<>();

  public CompletableFuture<JsonRpcResponse> register(long id) {
    CompletableFuture<JsonRpcResponse> future = new CompletableFuture<>();
    byId.put(id, future);
    return future;
  }

  public boolean complete(JsonRpcResponse response) {
    if (response.id() == null) {

      return false;
    }
    CompletableFuture<JsonRpcResponse> future = byId.remove(response.id());
    if (future == null) {
      return false;
    }
    future.complete(response);
    return true;
  }

  public boolean fail(long id, Throwable cause) {
    CompletableFuture<JsonRpcResponse> future = byId.remove(id);
    if (future == null) {
      return false;
    }
    future.completeExceptionally(cause);
    return true;
  }

  public void failAll(Throwable cause) {
    byId.values().forEach(f -> f.completeExceptionally(cause));
    byId.clear();
  }
}
