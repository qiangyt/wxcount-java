/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.infra.redis;

import io.lettuce.core.api.async.BaseRedisAsyncCommands;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class RedisLettuceAutoConfigurationTest {

  @Test
  @DisplayName("does not create BaseRedisAsyncCommands Bean when LettuceConnectionFactory missing")
  void noBean_whenNoConnectionFactory() {
    new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(RedisLettuceAutoConfiguration.class))
        .run(
            ctx -> {
              assertThat(ctx).doesNotHaveBean(BaseRedisAsyncCommands.class);
            });
  }
}
