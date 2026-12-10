/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("SystemException system error")
class SystemExceptionTest {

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
            return 500;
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
    SystemException ex = new SystemException(code);
    assertInstanceOf(BaseException.class, ex);
    assertInstanceOf(com.wxcount.common.exception.BaseException.class, ex);
  }

  @Test
  @DisplayName("getHttpStatus delegates to errorCode")
  void getHttpStatus_delegates() {
    SystemException ex = new SystemException(code);
    assertEquals(500, ex.getHttpStatus());
  }

  @Test
  @DisplayName("7 个构造器各自把 errorCode / overrideMessage / args / cause 装配到对应字段")
  void sevenConstructors_wireFieldsObservably() {
    RuntimeException cause = new RuntimeException("cause");
    Object[] args = new Object[] {"v"};

    SystemException codeOnly = new SystemException(code);
    assertSame(code, codeOnly.getErrorCode());
    assertEquals(code.messageKey(), codeOnly.getMessage());
    assertNull(codeOnly.getArgs());
    assertNull(codeOnly.getCause());

    SystemException withMessage = new SystemException(code, "msg");
    assertEquals("msg", withMessage.getMessage());

    SystemException withCause = new SystemException(code, cause);
    assertSame(cause, withCause.getCause());

    SystemException withMessageAndCause = new SystemException(code, "msg", cause);
    assertEquals("msg", withMessageAndCause.getMessage());
    assertSame(cause, withMessageAndCause.getCause());

    SystemException withArgs = new SystemException(code, args);
    assertSame(args, withArgs.getArgs());

    SystemException withArgsAndCause = new SystemException(code, args, cause);
    assertSame(args, withArgsAndCause.getArgs());
    assertSame(cause, withArgsAndCause.getCause());

    SystemException full = new SystemException(code, "msg", args, cause);
    assertEquals("msg", full.getMessage());
    assertSame(args, full.getArgs());
    assertSame(cause, full.getCause());
  }
}
