package com.wxcount.common.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("AuthException 鉴权失败")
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
  @DisplayName("instanceof BusinessException（D1 决策：401/403 视为业务 4xx 子集）")
  void instanceof_businessException() {
    AuthException ex = new AuthException(code);
    assertInstanceOf(BusinessException.class, ex);
    assertInstanceOf(BaseException.class, ex);
  }

  @Test
  @DisplayName("5 个构造器签名可用")
  void fiveConstructors_available() {
    new AuthException(code);
    new AuthException(code, "msg");
    new AuthException(code, new RuntimeException("cause"));
    new AuthException(code, "msg", new RuntimeException("cause"));
    new AuthException(code, new Object[] {"v"});
  }

  @Test
  @DisplayName("getHttpStatus 委托 errorCode")
  void getHttpStatus_delegates() {
    AuthException ex = new AuthException(code);
    assertEquals(403, ex.getHttpStatus());
  }

  @Test
  @DisplayName("构造器 with 401 httpStatus 成功")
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
  @DisplayName("构造器 with 500 httpStatus 抛 AssertionError")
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
}
