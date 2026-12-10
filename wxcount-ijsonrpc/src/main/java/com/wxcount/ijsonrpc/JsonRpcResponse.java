/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record JsonRpcResponse(Object result, JsonRpcError error, Long id) {

  public static JsonRpcResponse success(long id, Object result) {
    return new JsonRpcResponse(result, null, id);
  }

  public static JsonRpcResponse failure(long id, JsonRpcError error) {
    return new JsonRpcResponse(null, error, id);
  }
}
