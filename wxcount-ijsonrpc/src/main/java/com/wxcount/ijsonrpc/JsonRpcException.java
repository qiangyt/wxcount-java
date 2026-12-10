/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.exception.SystemException;

public class JsonRpcException extends SystemException {

  private final transient JsonRpcError rpcError;

  public JsonRpcException(JsonRpcError rpcError) {
    super(IjsonrpcErrorCode.PROTOCOL_VIOLATION, rpcError.message());
    this.rpcError = rpcError;
  }

  public JsonRpcException(IjsonrpcErrorCode code, String message) {
    super(code, message);
    this.rpcError = null;
  }

  public JsonRpcException(IjsonrpcErrorCode code, String message, Throwable cause) {
    super(code, message, cause);
    this.rpcError = null;
  }

  public JsonRpcError rpcError() {
    return rpcError;
  }
}
