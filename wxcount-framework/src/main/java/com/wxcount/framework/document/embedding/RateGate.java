/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.embedding;

public interface RateGate {

  void acquire(int estimatedTokens);

  final class GuavaRateGate implements RateGate {

    private final com.google.common.util.concurrent.RateLimiter requestsPerMinuteLimiter;
    private final com.google.common.util.concurrent.RateLimiter tokensPerMinuteLimiter;

    public GuavaRateGate(double requestsPerMinute, double tokensPerMinute) {

      this.requestsPerMinuteLimiter =
          com.google.common.util.concurrent.RateLimiter.create(requestsPerMinute / 60.0);
      this.tokensPerMinuteLimiter =
          com.google.common.util.concurrent.RateLimiter.create(tokensPerMinute / 60.0);
    }

    @Override
    public void acquire(int estimatedTokens) {
      requestsPerMinuteLimiter.acquire();
      tokensPerMinuteLimiter.acquire(Math.max(estimatedTokens, 1));
    }
  }
}
