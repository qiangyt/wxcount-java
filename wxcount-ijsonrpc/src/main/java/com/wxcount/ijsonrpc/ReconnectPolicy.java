/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BadRequestException;

public record ReconnectPolicy(long initialBackoffMs, long maxBackoffMs) {

  public static final ReconnectPolicy DEFAULT = new ReconnectPolicy(1000, 5000);

  public ReconnectPolicy {
    if (initialBackoffMs <= 0) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT,
          "initialBackoffMs must be positive: " + initialBackoffMs);
    }
    if (maxBackoffMs < initialBackoffMs) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT,
          "maxBackoffMs must be >= initialBackoffMs: " + maxBackoffMs + " < " + initialBackoffMs);
    }
  }

  public long backoffFor(int attempt) {
    long backoff = initialBackoffMs;
    for (int i = 1; i < attempt && backoff < maxBackoffMs; i++) {

      backoff = backoff <= maxBackoffMs / 2 ? backoff * 2 : maxBackoffMs;
    }
    return Math.min(backoff, maxBackoffMs);
  }
}
