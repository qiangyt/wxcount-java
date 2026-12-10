package com.wxcount.common.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("SystemException 系统错误")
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
  @DisplayName("7 个构造器签名可用")
  void sevenConstructors_available() {
    new SystemException(code);
    new SystemException(code, "msg");
    new SystemException(code, new RuntimeException("cause"));
    new SystemException(code, "msg", new RuntimeException("cause"));
    new SystemException(code, new Object[] {"v"});
    new SystemException(code, new Object[] {"v"}, new RuntimeException("cause"));
    new SystemException(code, "msg", new Object[] {"v"}, new RuntimeException("cause"));
  }

  @Test
  @DisplayName("getHttpStatus 委托 errorCode")
  void getHttpStatus_delegates() {
    SystemException ex = new SystemException(code);
    assertEquals(500, ex.getHttpStatus());
  }
}
