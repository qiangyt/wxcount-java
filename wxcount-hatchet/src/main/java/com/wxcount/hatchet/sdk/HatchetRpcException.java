/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.common.exception.BadGatewayException;
import io.grpc.StatusException;

@SuppressWarnings("PMD.UnnecessaryImport")
public final class HatchetRpcException extends BadGatewayException {

  private static final long serialVersionUID = 1L;

  public HatchetRpcException(String message, Throwable cause) {
    super(HatchetErrorCode.RPC_FAILED, message, cause);
  }
}
