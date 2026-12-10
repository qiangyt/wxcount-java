/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("BusinessException business error")
class BusinessExceptionTest {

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
  @DisplayName("instanceof BaseException")
  void instanceof_parent() {
    BusinessException ex = new BusinessException(code);
    assertInstanceOf(BaseException.class, ex);
    assertInstanceOf(com.wxcount.common.exception.BaseException.class, ex);
  }

  @Test
  @DisplayName("getHttpStatus delegates to errorCode")
  void getHttpStatus_delegates() {
    BusinessException ex = new BusinessException(code);
    assertEquals(400, ex.getHttpStatus());
  }

  @Test
  @DisplayName("8 个构造器各自把 errorCode / overrideMessage / args / cause 装配到对应字段")
  void sevenConstructors_wireFieldsObservably() {
    RuntimeException cause = new RuntimeException("cause");
    Object[] args = new Object[] {"v"};

    BusinessException codeOnly = new BusinessException(code);
    assertSame(code, codeOnly.getErrorCode());
    assertEquals(code.messageKey(), codeOnly.getMessage());
    assertNull(codeOnly.getArgs());
    assertNull(codeOnly.getCause());

    BusinessException withMessage = new BusinessException(code, "msg");
    assertEquals("msg", withMessage.getMessage());

    BusinessException withCause = new BusinessException(code, cause);
    assertSame(cause, withCause.getCause());

    BusinessException withMessageAndCause = new BusinessException(code, "msg", cause);
    assertEquals("msg", withMessageAndCause.getMessage());
    assertSame(cause, withMessageAndCause.getCause());

    BusinessException withArgs = new BusinessException(code, args);
    assertSame(args, withArgs.getArgs());

    BusinessException withMessageAndArgs = new BusinessException(code, "msg", args);
    assertEquals("msg", withMessageAndArgs.getMessage());
    assertSame(args, withMessageAndArgs.getArgs());
    assertNull(withMessageAndArgs.getCause());

    BusinessException withArgsAndCause = new BusinessException(code, args, cause);
    assertSame(args, withArgsAndCause.getArgs());
    assertSame(cause, withArgsAndCause.getCause());

    BusinessException full = new BusinessException(code, "msg", args, cause);
    assertEquals("msg", full.getMessage());
    assertSame(args, full.getArgs());
    assertSame(cause, full.getCause());
  }
}
