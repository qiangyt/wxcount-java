/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

public record PingPolicy(long pingIntervalMs, long pongTimeoutMs) {

  public static final PingPolicy DEFAULT = new PingPolicy(10_000, 30_000);

  public PingPolicy {
    if (pingIntervalMs <= 0 || pongTimeoutMs <= 0) {
      throw new IllegalArgumentException(
          "pingIntervalMs and pongTimeoutMs must be positive: "
              + pingIntervalMs
              + "/"
              + pongTimeoutMs);
    }
  }
}
