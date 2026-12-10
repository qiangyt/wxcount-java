/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.es;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EsPropertiesTest {

  @Test
  @DisplayName("default thread pool size = min(CPU*2, 32)")
  void defaultThreadPoolSize() {
    var props = new EsProperties();
    int expected = Math.min(Runtime.getRuntime().availableProcessors() * 2, 32);
    assertEquals(expected, props.getThreadPoolSize());
  }

  @Test
  @DisplayName("custom thread pool size")
  void customThreadPoolSize() {
    var props = new EsProperties();
    props.setThreadPoolSize(16);
    assertEquals(16, props.getThreadPoolSize());
  }
}
