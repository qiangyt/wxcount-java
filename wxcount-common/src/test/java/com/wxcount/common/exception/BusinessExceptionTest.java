/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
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
  @DisplayName("7 constructor signatures are available")
  void sevenConstructors_available() {
    new BusinessException(code);
    new BusinessException(code, "msg");
    new BusinessException(code, new RuntimeException("cause"));
    new BusinessException(code, "msg", new RuntimeException("cause"));
    new BusinessException(code, new Object[] {"v"});
    new BusinessException(code, new Object[] {"v"}, new RuntimeException("cause"));
    new BusinessException(code, "msg", new Object[] {"v"}, new RuntimeException("cause"));
  }

  @Test
  @DisplayName("getHttpStatus delegates to errorCode")
  void getHttpStatus_delegates() {
    BusinessException ex = new BusinessException(code);
    assertEquals(400, ex.getHttpStatus());
  }
}
