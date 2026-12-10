/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.easydoc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@DisplayName("EasyDocProperties config POJO")
class EasyDocPropertiesTest {

  @Test
  @DisplayName("defaults: baseUrl/mode/timeoutSeconds have defaults, apiKey has none (null)")
  void defaults() {
    EasyDocProperties props = new EasyDocProperties();

    assertEquals(
        "https://api.easylink-ai.com",
        props.getBaseUrl(),
        "baseUrl defaults to the cloud endpoint");
    assertEquals("pro", props.getParseMode(), "mode defaults to pro");
    assertEquals(300, props.getTimeoutSeconds(), "timeoutSeconds defaults to 300");
    assertNull(props.getApiKey(), "apiKey has no default (must be injected via env)");
  }

  @Test
  @DisplayName("setter/getter: all four fields writable and readable")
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
