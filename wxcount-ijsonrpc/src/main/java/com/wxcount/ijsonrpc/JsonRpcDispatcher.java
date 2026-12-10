/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class JsonRpcDispatcher {

  private final Map<String, JsonRpcMethodHandler> handlers = new ConcurrentHashMap<>();

  public void register(String serviceMethod, JsonRpcMethodHandler handler) {
    handlers.put(serviceMethod, handler);
  }

  public JsonRpcResponse dispatch(JsonRpcRequest request) {
    return dispatchAsync(request).join();
  }

  public CompletableFuture<JsonRpcResponse> dispatchAsync(JsonRpcRequest request) {
    long id = request.id();
    JsonRpcMethodHandler handler = handlers.get(request.method());
    if (handler == null) {
      return CompletableFuture.completedFuture(
          JsonRpcResponse.failure(id, JsonRpcError.methodNotFound(request.method())));
    }
    CompletableFuture<JsonRpcResponse> out = new CompletableFuture<>();
    try {
      Object result = handler.handle(request);
      if (result instanceof CompletableFuture<?> future) {
        future.whenComplete((value, thrown) -> out.complete(toResponse(id, value, thrown)));
      } else {
        out.complete(toResponse(id, result, null));
      }
    } catch (Exception e) {
      out.complete(failureResponse(id, e));
    }
    return out;
  }

  private static JsonRpcResponse toResponse(long id, Object result, Throwable thrown) {
    if (thrown != null) {
      return failureResponse(id, thrown);
    }
    if (result instanceof JsonRpcResponse response) {

      return new JsonRpcResponse(response.result(), response.error(), id);
    }
    return JsonRpcResponse.success(id, result);
  }

  private static JsonRpcResponse failureResponse(long id, Throwable e) {

    return JsonRpcResponse.failure(
        id, JsonRpcError.internalError(e.getMessage() != null ? e.getMessage() : e.toString()));
  }
}
