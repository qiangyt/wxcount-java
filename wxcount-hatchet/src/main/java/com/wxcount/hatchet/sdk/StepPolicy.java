package com.wxcount.hatchet.sdk;

public record StepPolicy(
    RetryPolicy retryPolicy, Timeout timeout, RateLimit rateLimit, Concurrency concurrency) {}
