/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.it.support;

import com.wxcount.kailash.client.test.KailashSlotExtension;
import com.wxcount.kailash.plugin.redis.KailashRedisSupport;
import com.wxcount.kailash.sdk.dto.SlotCredentials;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

public final class KailashRedisConnections {

  public static String extractHost(String endpoint) {
    if (endpoint == null) {
      return "localhost";
    }
    int slash = endpoint.indexOf("//");
    if (slash < 0) {
      return "localhost";
    }
    String afterScheme = endpoint.substring(slash + 2);
    int colon = afterScheme.indexOf(':');
    return colon > 0 ? afterScheme.substring(0, colon) : afterScheme;
  }

  public static String extractPort(String endpoint) {
    if (endpoint == null) {
      return "6379";
    }
    int slash = endpoint.indexOf("//");
    if (slash < 0) {
      return "6379";
    }
    String afterScheme = endpoint.substring(slash + 2);
    int colon = afterScheme.indexOf(':');
    return colon > 0 ? afterScheme.substring(colon + 1) : "6379";
  }

  private KailashRedisConnections() {}

  public static LettuceConnectionFactory connectionFactory(KailashSlotExtension redisSlot) {
    return connectionFactory(
        redisSlot.endpoint(), redisSlot.credentials(), redisSlot.slot().resourceName());
  }

  public static LettuceConnectionFactory connectionFactory(
      String endpoint, SlotCredentials credentials, String resourceName) {
    RedisStandaloneConfiguration config =
        new RedisStandaloneConfiguration(
            extractHost(endpoint), Integer.parseInt(extractPort(endpoint)));
    Integer dbIndex = KailashRedisSupport.parseDatabase(resourceName);
    if (dbIndex != null) {
      config.setDatabase(dbIndex);
    }
    if (credentials != null) {
      if (credentials.password() == null) {
        throw new IllegalArgumentException(
            "redis slot credentials must be a username+password group, got token group: "
                + credentials);
      }
      config.setUsername(credentials.username());
      config.setPassword(RedisPassword.of(credentials.password()));
    }
    LettuceConnectionFactory factory = new LettuceConnectionFactory(config);
    factory.afterPropertiesSet();
    return factory;
  }
}
