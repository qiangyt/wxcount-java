/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.redis;

import io.lettuce.core.api.async.BaseRedisAsyncCommands;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

public class RedisAsyncHealthIndicator implements HealthIndicator {

  private final BaseRedisAsyncCommands<String, String> redisAsyncCommands;
  private final Duration timeout;

  public RedisAsyncHealthIndicator(
      BaseRedisAsyncCommands<String, String> redisAsyncCommands, Duration timeout) {
    this.redisAsyncCommands = redisAsyncCommands;
    this.timeout = timeout;
  }

  @Override
  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  public Health health() {
    try {
      io.lettuce.core.RedisFuture<String> future = redisAsyncCommands.ping();
      String result = future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
      if ("PONG".equalsIgnoreCase(result)) {
        return Health.up().withDetail("async", "OK").build();
      }
      return Health.down().withDetail("error", "Unexpected ping response: " + result).build();
    } catch (Exception e) {
      @SuppressWarnings("PMD.UseConcurrentHashMap")
      Map<String, Object> details = new LinkedHashMap<>();
      details.put("error", e.getMessage());
      return Health.down().withDetails(details).build();
    }
  }
}
