/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("NotFoundException 404")
class NotFoundExceptionTest {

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
            return 404;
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
    NotFoundException ex = new NotFoundException(code);
    assertInstanceOf(BusinessException.class, ex);
    assertInstanceOf(com.wxcount.common.exception.BaseException.class, ex);
  }

  @Test
  @DisplayName("5 constructor signatures are available")
  void fiveConstructors_available() {
    new NotFoundException(code);
    new NotFoundException(code, "msg");
    new NotFoundException(code, new RuntimeException("cause"));
    new NotFoundException(code, "msg", new RuntimeException("cause"));
    new NotFoundException(code, new Object[] {"v"});
  }

  @Test
  @DisplayName("getHttpStatus delegates to errorCode")
  void getHttpStatus_delegates() {
    NotFoundException ex = new NotFoundException(code);
    assertEquals(404, ex.getHttpStatus());
  }
}
