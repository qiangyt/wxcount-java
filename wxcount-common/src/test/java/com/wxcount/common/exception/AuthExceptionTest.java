/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("AuthException authentication failure")
class AuthExceptionTest {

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
            return 403;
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
  @DisplayName(
      "instanceof BusinessException (D1 decision: 401/403 are treated as a business 4xx subset)")
  void instanceof_businessException() {
    AuthException ex = new AuthException(code);
    assertInstanceOf(BusinessException.class, ex);
    assertInstanceOf(BaseException.class, ex);
  }

  @Test
  @DisplayName("getHttpStatus delegates to errorCode")
  void getHttpStatus_delegates() {
    AuthException ex = new AuthException(code);
    assertEquals(403, ex.getHttpStatus());
  }

  @Test
  @DisplayName("constructor with 401 httpStatus succeeds")
  void constructor_with401HttpStatus_succeeds() {
    var code401 =
        new com.wxcount.common.error.ErrorCode() {
          @Override
          public String code() {
            return "TST-0002";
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
            return 2;
          }
        };
    AuthException ex = new AuthException(code401);
    assertEquals(401, ex.getHttpStatus());
  }

  @Test
  @DisplayName("constructor with 500 httpStatus throws AssertionError")
  void constructor_with500HttpStatus_throws() {
    var code500 =
        new com.wxcount.common.error.ErrorCode() {
          @Override
          public String code() {
            return "TST-0003";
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
            return 3;
          }
        };
    AssertionError ex = assertThrows(AssertionError.class, () -> new AuthException(code500));
    assertTrue(ex.getMessage().contains("401"));
  }

  @Test
  @DisplayName("5 个构造器各自把 errorCode / overrideMessage / args / cause 装配到对应字段")
  void fiveConstructors_wireFieldsObservably() {
    RuntimeException cause = new RuntimeException("cause");
    Object[] args = new Object[] {"v"};

    AuthException codeOnly = new AuthException(code);
    assertSame(code, codeOnly.getErrorCode());
    assertEquals(code.messageKey(), codeOnly.getMessage());
    assertNull(codeOnly.getArgs());
    assertNull(codeOnly.getCause());

    AuthException withMessage = new AuthException(code, "msg");
    assertEquals("msg", withMessage.getMessage());
    assertNull(withMessage.getCause());

    AuthException withCause = new AuthException(code, cause);
    assertSame(cause, withCause.getCause());
    assertEquals(code.messageKey(), withCause.getMessage());

    AuthException withMessageAndCause = new AuthException(code, "msg", cause);
    assertEquals("msg", withMessageAndCause.getMessage());
    assertSame(cause, withMessageAndCause.getCause());

    AuthException withArgs = new AuthException(code, args);
    assertSame(args, withArgs.getArgs());
    assertNull(withArgs.getCause());
  }
}
