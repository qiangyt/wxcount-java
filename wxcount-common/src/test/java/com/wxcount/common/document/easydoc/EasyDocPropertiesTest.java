package com.wxcount.common.document.easydoc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@DisplayName("EasyDocProperties 配置 POJO")
class EasyDocPropertiesTest {

  @Test
  @DisplayName("默认值：baseUrl/mode/timeoutSeconds 有默认，apiKey 无默认（null）")
  void defaults() {
    EasyDocProperties props = new EasyDocProperties();

    assertEquals("https://api.easylink-ai.com", props.getBaseUrl(), "baseUrl 默认云端地址");
    assertEquals("pro", props.getParseMode(), "mode 默认 pro");
    assertEquals(300, props.getTimeoutSeconds(), "timeoutSeconds 默认 300");
    assertNull(props.getApiKey(), "apiKey 无默认（必须由 env 注入）");
  }

  @Test
  @DisplayName("setter/getter：四字段可写可读")
  void settersGetters() {
    EasyDocProperties props = new EasyDocProperties();
    props.setBaseUrl("http://intranet:8005");
    props.setApiKey("test-key");
    props.setParseMode("hx_premium1");
    props.setTimeoutSeconds(600);

    assertEquals("http://intranet:8005", props.getBaseUrl());
    assertEquals("test-key", props.getApiKey());
    assertEquals("hx_premium1", props.getParseMode());
    assertEquals(600, props.getTimeoutSeconds());
  }
}
