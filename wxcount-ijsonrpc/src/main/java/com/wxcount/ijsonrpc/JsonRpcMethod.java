/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

public record JsonRpcMethod(String serviceName, String methodName) {

  public static JsonRpcMethod of(String fullQualified) {
    int i = fullQualified == null ? -1 : fullQualified.lastIndexOf('.');
    if (i <= 0 || i == fullQualified.length() - 1) {
      throw new JsonRpcException(
          new JsonRpcError(JsonRpcError.INVALID_REQUEST, "invalid method: " + fullQualified, null));
    }
    return new JsonRpcMethod(fullQualified.substring(0, i), fullQualified.substring(i + 1));
  }
}
