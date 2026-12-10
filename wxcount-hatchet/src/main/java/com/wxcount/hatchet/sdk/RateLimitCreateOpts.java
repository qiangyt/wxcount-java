package com.wxcount.hatchet.sdk;

public record RateLimitCreateOpts(String key, int limit, int duration) {}
