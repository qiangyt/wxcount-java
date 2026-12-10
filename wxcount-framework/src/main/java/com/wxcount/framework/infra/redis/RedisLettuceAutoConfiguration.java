/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.redis;

import com.wxcount.common.exception.SystemException;
import com.wxcount.framework.infra.InfraErrorCode;
import io.lettuce.core.AbstractRedisClient;
import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulConnection;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.async.BaseRedisAsyncCommands;
import io.lettuce.core.api.reactive.BaseRedisReactiveCommands;
import io.lettuce.core.cluster.api.StatefulRedisClusterConnection;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

@AutoConfiguration(
    afterName = "org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration")
@ConditionalOnClass(name = "io.lettuce.core.api.async.RedisAsyncCommands")
@ConditionalOnBean(LettuceConnectionFactory.class)
@EnableConfigurationProperties(RedisProperties.class)
public class RedisLettuceAutoConfiguration {

  @Bean(destroyMethod = "close")
  @SuppressWarnings("PMD.CloseResource")
  @ConditionalOnMissingBean(name = "wxRedisStringConnection")
  public StatefulConnection<String, String> wxRedisStringConnection(
      LettuceConnectionFactory connectionFactory) {
    AbstractRedisClient nativeClient = connectionFactory.getRequiredNativeClient();
    if (nativeClient instanceof RedisClient client) {
      return client.connect();
    }
    throw new SystemException(
        InfraErrorCode.REDIS_CLIENT_TYPE_MISMATCH,
        "Expected RedisClient but got: " + nativeClient.getClass().getName());
  }

  @Bean
  @SuppressWarnings({"PMD.CloseResource", "unchecked"})
  @ConditionalOnMissingBean
  public BaseRedisAsyncCommands<String, String> redisAsyncCommands(
      StatefulConnection<String, String> connection) {
    if (connection instanceof StatefulRedisConnection<?, ?> c) {
      return (BaseRedisAsyncCommands<String, String>) c.async();
    }
    if (connection instanceof StatefulRedisClusterConnection<?, ?> c) {
      return (BaseRedisAsyncCommands<String, String>) c.async();
    }
    throw new SystemException(
        InfraErrorCode.REDIS_CLIENT_TYPE_MISMATCH,
        "Unsupported connection type for async commands: " + connection.getClass().getName());
  }

  @Bean
  @SuppressWarnings({"PMD.CloseResource", "unchecked"})
  @ConditionalOnMissingBean
  public BaseRedisReactiveCommands<String, String> redisReactiveCommands(
      StatefulConnection<String, String> connection) {
    if (connection instanceof StatefulRedisConnection<?, ?> c) {
      return (BaseRedisReactiveCommands<String, String>) c.reactive();
    }
    if (connection instanceof StatefulRedisClusterConnection<?, ?> c) {
      return (BaseRedisReactiveCommands<String, String>) c.reactive();
    }
    throw new SystemException(
        InfraErrorCode.REDIS_CLIENT_TYPE_MISMATCH,
        "Unsupported connection type for reactive commands: " + connection.getClass().getName());
  }

  @Bean
  @ConditionalOnMissingBean
  public RedisAsyncHealthIndicator redisAsyncHealthIndicator(
      BaseRedisAsyncCommands<String, String> redisAsyncCommands, RedisProperties properties) {
    return new RedisAsyncHealthIndicator(redisAsyncCommands, properties.getAsyncTimeout());
  }
}
