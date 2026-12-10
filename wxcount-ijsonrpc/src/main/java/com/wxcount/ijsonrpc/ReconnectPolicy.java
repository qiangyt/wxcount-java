/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

public record ReconnectPolicy(long initialBackoffMs, long maxBackoffMs) {

  public static final ReconnectPolicy DEFAULT = new ReconnectPolicy(1000, 5000);

  public ReconnectPolicy {
    if (initialBackoffMs <= 0) {
      throw new IllegalArgumentException("initialBackoffMs must be positive: " + initialBackoffMs);
    }
    if (maxBackoffMs < initialBackoffMs) {
      throw new IllegalArgumentException(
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
