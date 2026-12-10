/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BadRequestException;

public record PingPolicy(long pingIntervalMs, long pongTimeoutMs) {

  public static final PingPolicy DEFAULT = new PingPolicy(10_000, 30_000);

  public PingPolicy {
    if (pingIntervalMs <= 0 || pongTimeoutMs <= 0) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT,
          "pingIntervalMs and pongTimeoutMs must be positive: "
              + pingIntervalMs
              + "/"
              + pongTimeoutMs);
    }
  }
}
