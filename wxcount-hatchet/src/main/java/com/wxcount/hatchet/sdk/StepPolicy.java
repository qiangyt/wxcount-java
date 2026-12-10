/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public record StepPolicy(
    RetryPolicy retryPolicy, Timeout timeout, RateLimit rateLimit, Concurrency concurrency) {}
