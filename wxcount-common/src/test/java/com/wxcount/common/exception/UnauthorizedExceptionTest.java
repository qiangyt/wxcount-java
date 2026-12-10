/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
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
  @DisplayName("getHttpStatus delegates to errorCode")
  void getHttpStatus_delegates() {
    UnauthorizedException ex = new UnauthorizedException(code);
    assertEquals(401, ex.getHttpStatus());
  }

  @Test
  @DisplayName("5 个构造器各自把 errorCode / overrideMessage / args / cause 装配到对应字段")
  void fiveConstructors_wireFieldsObservably() {
    RuntimeException cause = new RuntimeException("cause");
    Object[] args = new Object[] {"v"};

    UnauthorizedException codeOnly = new UnauthorizedException(code);
    assertSame(code, codeOnly.getErrorCode());
    assertEquals(code.messageKey(), codeOnly.getMessage());
    assertNull(codeOnly.getArgs());
    assertNull(codeOnly.getCause());

    UnauthorizedException withMessage = new UnauthorizedException(code, "msg");
    assertEquals("msg", withMessage.getMessage());
    assertNull(withMessage.getCause());

    UnauthorizedException withCause = new UnauthorizedException(code, cause);
    assertSame(cause, withCause.getCause());
    assertEquals(code.messageKey(), withCause.getMessage());

    UnauthorizedException withMessageAndCause = new UnauthorizedException(code, "msg", cause);
    assertEquals("msg", withMessageAndCause.getMessage());
    assertSame(cause, withMessageAndCause.getCause());

    UnauthorizedException withArgs = new UnauthorizedException(code, args);
    assertSame(args, withArgs.getArgs());
    assertNull(withArgs.getCause());
  }
}
