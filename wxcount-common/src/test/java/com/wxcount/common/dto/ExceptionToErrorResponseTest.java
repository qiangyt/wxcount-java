package com.wxcount.common.dto;

import com.wxcount.common.error.ErrorCode;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.AuthException;
import com.wxcount.common.exception.BusinessException;
import com.wxcount.common.exception.ForbiddenException;
import com.wxcount.common.exception.SystemException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@DisplayName("异常 → ErrorResponse 串联")
class ExceptionToErrorResponseTest {

  private static ErrorCode stub(String code, String messageKey, int httpStatus) {
    return new ErrorCode() {
      @Override
      public String code() {
        return code;
      }

      @Override
      public String messageKey() {
        return messageKey;
      }

      @Override
      public int httpStatus() {
        return httpStatus;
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
  @DisplayName("BusinessException → ErrorResponse 完整映射")
  void businessException_mapsToErrorResponse() {
    BusinessException ex =
        new BusinessException(
            stub("TST-4001", "biz failure", 400), "internal failure", new Object[] {42}, null);
    ErrorResponse resp = ErrorResponse.of(ex);
    assertEquals("TST-4001", resp.code());
    assertEquals("internal failure", resp.message());
    assertEquals("biz failure", resp.messageKey());
    assertArrayEquals(new Object[] {42}, resp.args());
  }

  @Test
  @DisplayName("AuthException → ErrorResponse")
  void authException_mapsToErrorResponse() {
    AuthException ex = new AuthException(stub("TST-4031", "forbidden", 403));
    ErrorResponse resp = ErrorResponse.of(ex);
    assertEquals("TST-4031", resp.code());
  }

  @Test
  @DisplayName("SystemException + overrideMessage → ErrorResponse")
  void systemException_overrideMessage() {
    SystemException ex = new SystemException(SystemErrorCode.INTERNAL_ERROR, "系统异常");
    ErrorResponse resp = ErrorResponse.of(ex);
    assertEquals("系统异常", resp.message());
  }

  @Test
  @DisplayName("ForbiddenException + empty details → ErrorResponse")
  void forbiddenException_nullArgs() {
    ForbiddenException ex = new ForbiddenException(stub("TST-4032", "no permission", 403));
    ErrorResponse resp = ErrorResponse.of(ex);
    assertNull(resp.args());
  }
}
