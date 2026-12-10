package com.wxcount.framework.infra.es;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EsPropertiesTest {

  @Test
  @DisplayName("默认线程池大小 = min(CPU×2, 32)")
  void defaultThreadPoolSize() {
    var props = new EsProperties();
    int expected = Math.min(Runtime.getRuntime().availableProcessors() * 2, 32);
    assertEquals(expected, props.getThreadPoolSize());
  }

  @Test
  @DisplayName("自定义线程池大小")
  void customThreadPoolSize() {
    var props = new EsProperties();
    props.setThreadPoolSize(16);
    assertEquals(16, props.getThreadPoolSize());
  }
}
