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
  @DisplayName("getCurrentTenantCode 未设置时抛 TenantContextNotSetException")
  void getCurrentTenantCode_throws_when_not_set() {
    assertThrows(TenantContextNotSetException.class, context::getCurrentTenantCode);
  }

  @Test
  @DisplayName("setCurrentTenantCode 后 getCurrentTenantCode 返回相同值")
  void set_then_get_returns_same_value() {
    context.setCurrentTenantCode("guolian");

    String actual = context.getCurrentTenantCode();

    assertEquals("guolian", actual);
  }

  @Test
  @DisplayName("setCurrentTenantCode(null) 抛 TenantContextNotSetException")
  void set_throws_when_null() {
    assertThrows(TenantContextNotSetException.class, () -> context.setCurrentTenantCode(null));
  }

  @Test
  @DisplayName("setCurrentTenantCode(\"\") 抛 TenantContextNotSetException（不允许空字符串）")
  void set_throws_when_blank() {
    assertThrows(TenantContextNotSetException.class, () -> context.setCurrentTenantCode(""));
  }

  @Test
  @DisplayName("clear 后再 get 抛 TenantContextNotSetException")
  void clear_then_get_throws() {
    context.setCurrentTenantCode("minsheng");
    context.clear();

    assertThrows(TenantContextNotSetException.class, context::getCurrentTenantCode);
  }

  @Test
  @DisplayName("set 多次覆盖：最后值生效")
  void set_overrides_previous_value() {
    context.setCurrentTenantCode("guolian");
    context.setCurrentTenantCode("minsheng");

    assertEquals("minsheng", context.getCurrentTenantCode());
  }
}
