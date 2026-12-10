package com.wxcount.framework.hatchet.sdk;

public record StepPolicy(
    RetryPolicy retryPolicy, Timeout timeout, RateLimit rateLimit, Concurrency concurrency) {}
