package com.wxcount.common.error;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("SystemErrorCode 横切种子码")
class SystemErrorCodeTest {

  @Test
  @DisplayName("values 数量为 11")
  void values_countIs11() {
    assertEquals(11, SystemErrorCode.values().length);
  }

  @ParameterizedTest(name = "{0} code 以 SYS- 开头")
  @DisplayName("code 以 SYS- 前缀开头")
  @EnumSource(SystemErrorCode.class)
  void code_startsWithSysPrefix(SystemErrorCode ec) {
    assertTrue(ec.code().startsWith("SYS-"));
  }

  @ParameterizedTest(name = "{0} httpStatus 在有效范围")
  @DisplayName("httpStatus 均为有效值")
  @EnumSource(SystemErrorCode.class)
  void httpStatus_isValidRange(SystemErrorCode ec) {
    assertTrue(ec.httpStatus() >= 400 && ec.httpStatus() <= 599);
  }

  @ParameterizedTest(name = "{0} isValid == true")
  @DisplayName("所有码格式合法")
  @EnumSource(SystemErrorCode.class)
  void isValid_allTrue(SystemErrorCode ec) {
    assertTrue(ec.isValid());
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("每个枚举值都能正常调用 messageKey()")
  @EnumSource(SystemErrorCode.class)
  void messageKey_returnsNonNull(SystemErrorCode ec) {
    assertTrue(ec.messageKey() != null && !ec.messageKey().isEmpty());
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("每个枚举值都能正常调用 modulePrefix()")
  @EnumSource(SystemErrorCode.class)
  void modulePrefix_returnsSys(SystemErrorCode ec) {
    assertEquals("SYS", ec.modulePrefix());
  }

  @Test
  @DisplayName("所有 SYS 码注册到 ErrorCodeRegistry")
  void allSysCodes_registeredInRegistry() {
    for (SystemErrorCode ec : SystemErrorCode.values()) {
      assertTrue(ErrorCodeRegistry.isRegistered(ec.code()), () -> ec.code() + " 未注册");
    }
  }
}
