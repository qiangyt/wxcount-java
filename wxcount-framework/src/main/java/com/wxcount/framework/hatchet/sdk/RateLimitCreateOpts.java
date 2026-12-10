package com.wxcount.framework.hatchet.sdk;

public record RateLimitCreateOpts(String key, int limit, int duration) {}
