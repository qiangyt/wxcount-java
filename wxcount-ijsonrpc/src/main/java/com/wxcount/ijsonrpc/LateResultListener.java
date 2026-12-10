/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

@FunctionalInterface
public interface LateResultListener {

  void onLateResult(String connectionKey, String correlation, JsonRpcResponse response);
}
