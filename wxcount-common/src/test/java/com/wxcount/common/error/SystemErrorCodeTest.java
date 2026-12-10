/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.error;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("SystemErrorCode cross-cutting seed codes")
class SystemErrorCodeTest {

  @Test
  @DisplayName("values count is 11")
  void values_countIs11() {
    assertEquals(11, SystemErrorCode.values().length);
  }

  @ParameterizedTest(name = "{0} code starts with SYS-")
  @DisplayName("code starts with the SYS- prefix")
  @EnumSource(SystemErrorCode.class)
  void code_startsWithSysPrefix(SystemErrorCode ec) {
    assertTrue(ec.code().startsWith("SYS-"));
  }

  @ParameterizedTest(name = "{0} httpStatus is in the valid range")
  @DisplayName("httpStatus values are all valid")
  @EnumSource(SystemErrorCode.class)
  void httpStatus_isValidRange(SystemErrorCode ec) {
    assertTrue(ec.httpStatus() >= 400 && ec.httpStatus() <= 599);
  }

  @ParameterizedTest(name = "{0} isValid == true")
  @DisplayName("all code formats are valid")
  @EnumSource(SystemErrorCode.class)
  void isValid_allTrue(SystemErrorCode ec) {
    assertTrue(ec.isValid());
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("messageKey() can be called on every enum value")
  @EnumSource(SystemErrorCode.class)
  void messageKey_returnsNonNull(SystemErrorCode ec) {
    assertTrue(ec.messageKey() != null && !ec.messageKey().isEmpty());
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("modulePrefix() can be called on every enum value")
  @EnumSource(SystemErrorCode.class)
  void modulePrefix_returnsSys(SystemErrorCode ec) {
    assertEquals("SYS", ec.modulePrefix());
  }

  @Test
  @DisplayName("all SYS codes are registered in ErrorCodeRegistry")
  void allSysCodes_registeredInRegistry() {
    for (SystemErrorCode ec : SystemErrorCode.values()) {
      assertTrue(ErrorCodeRegistry.isRegistered(ec.code()), () -> ec.code() + " is not registered");
    }
  }
}
