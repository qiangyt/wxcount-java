/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.redis;

import com.wxcount.common.exception.SystemException;
import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.async.BaseRedisAsyncCommands;
import io.lettuce.core.api.async.RedisAsyncCommands;
import io.lettuce.core.api.reactive.RedisReactiveCommands;
import io.lettuce.core.cluster.RedisClusterClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("RedisLettuceAutoConfiguration")
class RedisLettuceAutoConfigurationTest {

  @Test
  @DisplayName("no LettuceConnectionFactory -> BaseRedisAsyncCommands Bean not created")
  void noBean_whenNoConnectionFactory() {
    new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(RedisLettuceAutoConfiguration.class))
        .run(ctx -> assertThat(ctx).doesNotHaveBean(BaseRedisAsyncCommands.class));
  }

  @Test
  @DisplayName("LettuceConnectionFactory present (standalone RedisClient) -> all 4 beans assembled")
  void assemblesAllBeans_whenStandaloneClient() {
    LettuceConnectionFactory factory = mock(LettuceConnectionFactory.class);
    RedisClient redisClient = mock(RedisClient.class);
    @SuppressWarnings("unchecked")
    StatefulRedisConnection<String, String> connection = mock(StatefulRedisConnection.class);
    @SuppressWarnings("unchecked")
    RedisAsyncCommands<String, String> asyncCommands = mock(RedisAsyncCommands.class);
    @SuppressWarnings("unchecked")
    RedisReactiveCommands<String, String> reactiveCommands = mock(RedisReactiveCommands.class);

    when(factory.getRequiredNativeClient()).thenReturn(redisClient);
    when(redisClient.connect()).thenReturn(connection);
    when(connection.async()).thenReturn(asyncCommands);
    when(connection.reactive()).thenReturn(reactiveCommands);

    new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(RedisLettuceAutoConfiguration.class))
        .withBean(LettuceConnectionFactory.class, () -> factory)
        .run(
            ctx -> {
              assertThat(ctx).hasBean("wxRedisStringConnection");
              assertThat(ctx).hasBean("redisAsyncCommands");
              assertThat(ctx).hasBean("redisReactiveCommands");
              assertThat(ctx).hasBean("redisAsyncHealthIndicator");

              assertThat(ctx.getBean("redisAsyncCommands")).isSameAs(asyncCommands);
              assertThat(ctx.getBean("redisReactiveCommands")).isSameAs(reactiveCommands);
              assertThat(ctx.getBean("wxRedisStringConnection")).isSameAs(connection);
              assertThat(ctx.getBean("redisAsyncHealthIndicator"))
                  .isInstanceOf(RedisAsyncHealthIndicator.class);
            });
  }

  @Test
  @DisplayName(
      "native client is a clustered RedisClusterClient -> wxRedisStringConnection throws SystemException (type mismatch)")
  void clusterClient_throwsTypeMismatch() {
    LettuceConnectionFactory factory = mock(LettuceConnectionFactory.class);
    RedisClusterClient clusterClient = mock(RedisClusterClient.class);
    when(factory.getRequiredNativeClient()).thenReturn(clusterClient);

    new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(RedisLettuceAutoConfiguration.class))
        .withBean(LettuceConnectionFactory.class, () -> factory)
        .run(
            ctx -> {

              assertThat(ctx).hasFailed();
              assertThat(ctx.getStartupFailure()).hasRootCauseInstanceOf(SystemException.class);
            });
  }
}
