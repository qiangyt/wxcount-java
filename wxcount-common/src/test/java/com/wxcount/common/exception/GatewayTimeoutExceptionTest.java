/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("GatewayTimeoutException 504")
class GatewayTimeoutExceptionTest {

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
            return 504;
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
    GatewayTimeoutException ex = new GatewayTimeoutException(code);
    assertInstanceOf(SystemException.class, ex);
    assertInstanceOf(com.wxcount.common.exception.BaseException.class, ex);
  }

  @Test
  @DisplayName("5 constructor signatures are available")
  void fiveConstructors_available() {
    new GatewayTimeoutException(code);
    new GatewayTimeoutException(code, "msg");
    new GatewayTimeoutException(code, new RuntimeException("cause"));
    new GatewayTimeoutException(code, "msg", new RuntimeException("cause"));
    new GatewayTimeoutException(code, new Object[] {"v"});
  }

  @Test
  @DisplayName("getHttpStatus delegates to errorCode")
  void getHttpStatus_delegates() {
    GatewayTimeoutException ex = new GatewayTimeoutException(code);
    assertEquals(504, ex.getHttpStatus());
  }
}
