/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record JsonRpcError(int code, String message, Object data) {

  public static final int PARSE_ERROR = -32_700;

  public static final int INVALID_REQUEST = -32_600;

  public static final int METHOD_NOT_FOUND = -32_601;

  public static final int INTERNAL_ERROR = -32_603;

  public static JsonRpcError methodNotFound(String method) {
    return new JsonRpcError(METHOD_NOT_FOUND, "method not found: " + method, null);
  }

  public static JsonRpcError internalError(String message) {
    return new JsonRpcError(
        INTERNAL_ERROR, message != null ? message : "internal error (no message)", null);
  }
}
