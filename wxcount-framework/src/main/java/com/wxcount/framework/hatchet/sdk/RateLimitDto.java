package com.wxcount.framework.hatchet.sdk;

public record RateLimitDto(String key, int limit, int duration) {}
