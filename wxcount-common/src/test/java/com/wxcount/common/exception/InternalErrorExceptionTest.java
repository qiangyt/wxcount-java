/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("InternalErrorException 500")
class InternalErrorExceptionTest {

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
  @DisplayName("instanceof SystemException")
  void instanceof_parent() {
    InternalErrorException ex = new InternalErrorException(code);
    assertInstanceOf(SystemException.class, ex);
    assertInstanceOf(com.wxcount.common.exception.BaseException.class, ex);
  }

  @Test
  @DisplayName("5 constructor signatures are available")
  void fiveConstructors_available() {
    new InternalErrorException(code);
    new InternalErrorException(code, "msg");
    new InternalErrorException(code, new RuntimeException("cause"));
    new InternalErrorException(code, "msg", new RuntimeException("cause"));
    new InternalErrorException(code, new Object[] {"v"});
  }

  @Test
  @DisplayName("getHttpStatus delegates to errorCode")
  void getHttpStatus_delegates() {
    InternalErrorException ex = new InternalErrorException(code);
    assertEquals(500, ex.getHttpStatus());
  }
}
