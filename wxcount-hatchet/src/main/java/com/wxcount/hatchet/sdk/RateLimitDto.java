package com.wxcount.hatchet.sdk;

public record RateLimitDto(String key, int limit, int duration) {}
