/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("BadRequestException 400")
class BadRequestExceptionTest {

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
            return 400;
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
  @DisplayName("instanceof BusinessException")
  void instanceof_parent() {
    BadRequestException ex = new BadRequestException(code);
    assertInstanceOf(BusinessException.class, ex);
    assertInstanceOf(com.wxcount.common.exception.BaseException.class, ex);
  }

  @Test
  @DisplayName("getHttpStatus delegates to errorCode")
  void getHttpStatus_delegates() {
    BadRequestException ex = new BadRequestException(code);
    assertEquals(400, ex.getHttpStatus());
  }

  @Test
  @DisplayName("7 个构造器各自把 errorCode / overrideMessage / args / cause 装配到对应字段")
  void fiveConstructors_wireFieldsObservably() {
    RuntimeException cause = new RuntimeException("cause");
    Object[] args = new Object[] {"v"};

    BadRequestException codeOnly = new BadRequestException(code);
    assertSame(code, codeOnly.getErrorCode());
    assertEquals(code.messageKey(), codeOnly.getMessage());
    assertNull(codeOnly.getArgs());
    assertNull(codeOnly.getCause());

    BadRequestException withMessage = new BadRequestException(code, "msg");
    assertEquals("msg", withMessage.getMessage());
    assertNull(withMessage.getCause());

    BadRequestException withCause = new BadRequestException(code, cause);
    assertSame(cause, withCause.getCause());
    assertEquals(code.messageKey(), withCause.getMessage());

    BadRequestException withMessageAndCause = new BadRequestException(code, "msg", cause);
    assertEquals("msg", withMessageAndCause.getMessage());
    assertSame(cause, withMessageAndCause.getCause());

    BadRequestException withArgs = new BadRequestException(code, args);
    assertSame(args, withArgs.getArgs());
    assertNull(withArgs.getCause());

    BadRequestException withMessageAndArgs = new BadRequestException(code, "msg", args);
    assertEquals("msg", withMessageAndArgs.getMessage());
    assertSame(args, withMessageAndArgs.getArgs());
    assertNull(withMessageAndArgs.getCause());

    BadRequestException full = new BadRequestException(code, "msg", args, cause);
    assertEquals("msg", full.getMessage());
    assertSame(args, full.getArgs());
    assertSame(cause, full.getCause());
  }
}
