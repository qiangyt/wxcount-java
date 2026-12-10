/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

public record StepPolicy(
    RetryPolicy retryPolicy, Timeout timeout, RateLimit rateLimit, Concurrency concurrency) {}
