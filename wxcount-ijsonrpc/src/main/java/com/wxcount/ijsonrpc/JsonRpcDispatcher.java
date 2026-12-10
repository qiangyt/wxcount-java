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
    long id = request.id();
    JsonRpcMethodHandler handler = handlers.get(request.method());
    if (handler == null) {
      return JsonRpcResponse.failure(id, JsonRpcError.methodNotFound(request.method()));
    }
    try {
      Object result = handler.handle(request);
      if (result instanceof CompletableFuture<?> future) {
        result = future.join();
      }
      if (result instanceof JsonRpcResponse response) {
        return response;
      }
      return JsonRpcResponse.success(id, result);
    } catch (Exception e) {

      return JsonRpcResponse.failure(
          id, JsonRpcError.internalError(e.getMessage() != null ? e.getMessage() : e.toString()));
    }
  }
}
