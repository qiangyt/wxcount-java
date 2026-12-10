/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

@FunctionalInterface
public interface JsonRpcMethodHandler {

  @SuppressWarnings("PMD.SignatureDeclareThrowsException")
  @SuppressFBWarnings("THROWS_METHOD_THROWS_CLAUSE_BASIC_EXCEPTION")
  Object handle(JsonRpcRequest request) throws Exception;
}
