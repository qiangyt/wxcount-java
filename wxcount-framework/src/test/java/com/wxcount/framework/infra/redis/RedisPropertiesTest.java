/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.redis;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RedisPropertiesTest {

  @Test
  @DisplayName("default asyncTimeout is 5s")
  void defaultAsyncTimeout() {
    var props = new RedisProperties();
    assertEquals(Duration.ofSeconds(5), props.getAsyncTimeout());
  }

  @Test
  @DisplayName("custom asyncTimeout")
  void customAsyncTimeout() {
    var props = new RedisProperties();
    props.setAsyncTimeout(Duration.ofSeconds(10));
    assertEquals(Duration.ofSeconds(10), props.getAsyncTimeout());
  }
}
