/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("UnprocessableEntityException 422")
class UnprocessableEntityExceptionTest {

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
            return 422;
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
    UnprocessableEntityException ex = new UnprocessableEntityException(code);
    assertInstanceOf(BusinessException.class, ex);
    assertInstanceOf(com.wxcount.common.exception.BaseException.class, ex);
  }

  @Test
  @DisplayName("5 constructor signatures are available")
  void fiveConstructors_available() {
    new UnprocessableEntityException(code);
    new UnprocessableEntityException(code, "msg");
    new UnprocessableEntityException(code, new RuntimeException("cause"));
    new UnprocessableEntityException(code, "msg", new RuntimeException("cause"));
    new UnprocessableEntityException(code, new Object[] {"v"});
  }

  @Test
  @DisplayName("getHttpStatus delegates to errorCode")
  void getHttpStatus_delegates() {
    UnprocessableEntityException ex = new UnprocessableEntityException(code);
    assertEquals(422, ex.getHttpStatus());
  }
}
