/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record JsonRpcRequest(String jsonrpc, String method, Object params, Long id) {

  public static final String V2_0 = "2.0";

  public static JsonRpcRequest call(String method, Object params, long id) {
    return new JsonRpcRequest(V2_0, method, params, id);
  }

  public static JsonRpcRequest notify(String method, Object params) {
    return new JsonRpcRequest(V2_0, method, params, null);
  }

  public boolean isNotification() {
    return id == null;
  }
}
