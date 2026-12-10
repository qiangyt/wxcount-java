/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TenantContextCodeApiTest {

  private ThreadLocalTenantContext context;

  @BeforeEach
  void setUp() {
    context = new ThreadLocalTenantContext();
  }

  @AfterEach
  void tearDown() {
    context.clear();
  }

  @Test
  @DisplayName("getCurrentTenantCode throws TenantContextNotSetException when not set")
  void getCurrentTenantCode_throws_when_not_set() {
    assertThrows(TenantContextNotSetException.class, context::getCurrentTenantCode);
  }

  @Test
  @DisplayName("getCurrentTenantCode returns the same value after setCurrentTenantCode")
  void set_then_get_returns_same_value() {
    context.setCurrentTenantCode("guolian");

    String actual = context.getCurrentTenantCode();

    assertEquals("guolian", actual);
  }

  @Test
  @DisplayName("setCurrentTenantCode(null) throws TenantContextNotSetException")
  void set_throws_when_null() {
    assertThrows(TenantContextNotSetException.class, () -> context.setCurrentTenantCode(null));
  }

  @Test
  @DisplayName(
      "setCurrentTenantCode(\"\") throws TenantContextNotSetException (empty string not allowed)")
  void set_throws_when_blank() {
    assertThrows(TenantContextNotSetException.class, () -> context.setCurrentTenantCode(""));
  }

  @Test
  @DisplayName("get after clear throws TenantContextNotSetException")
  void clear_then_get_throws() {
    context.setCurrentTenantCode("minsheng");
    context.clear();

    assertThrows(TenantContextNotSetException.class, context::getCurrentTenantCode);
  }

  @Test
  @DisplayName("multiple set calls override: last value wins")
  void set_overrides_previous_value() {
    context.setCurrentTenantCode("guolian");
    context.setCurrentTenantCode("minsheng");

    assertEquals("minsheng", context.getCurrentTenantCode());
  }
}
