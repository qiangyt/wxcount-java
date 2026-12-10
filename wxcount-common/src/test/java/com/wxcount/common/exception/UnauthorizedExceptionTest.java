/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("UnauthorizedException 401")
class UnauthorizedExceptionTest {

  private com.wxcount.common.error.ErrorCode code;

  @BeforeEach
  void setUp() {
    code =
        new com.wxcount.common.error.ErrorCode() {
          @Override
          public String code() {
            return "TST-0001";
          }

          @Override
          public String messageKey() {
            return "t";
          }

          @Override
          public int httpStatus() {
            return 401;
          }

          @Override
          public String modulePrefix() {
            return "TST";
          }

          @Override
          public int sequence() {
            return 1;
          }
        };
  }

  @Test
  @DisplayName("instanceof AuthException")
  void instanceof_parent() {
    UnauthorizedException ex = new UnauthorizedException(code);
    assertInstanceOf(AuthException.class, ex);
    assertInstanceOf(com.wxcount.common.exception.BaseException.class, ex);
  }

  @Test
  @DisplayName("5 constructor signatures are available")
  void fiveConstructors_available() {
    new UnauthorizedException(code);
    new UnauthorizedException(code, "msg");
    new UnauthorizedException(code, new RuntimeException("cause"));
    new UnauthorizedException(code, "msg", new RuntimeException("cause"));
    new UnauthorizedException(code, new Object[] {"v"});
  }

  @Test
  @DisplayName("getHttpStatus delegates to errorCode")
  void getHttpStatus_delegates() {
    UnauthorizedException ex = new UnauthorizedException(code);
    assertEquals(401, ex.getHttpStatus());
  }
}
