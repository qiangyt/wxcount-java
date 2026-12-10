package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("BaseException 抽象根")
class BaseExceptionTest {

  private ErrorCode testCode;

  @BeforeEach
  void setUp() {
    testCode =
        new ErrorCode() {
          @Override
          public String code() {
            return "TST-0001";
          }

          @Override
          public String messageKey() {
            return "test.error";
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

  private static class StubException extends BaseException {
    StubException(ErrorCode errorCode) {
      super(errorCode);
    }

    StubException(ErrorCode errorCode, String overrideMessage) {
      super(errorCode, overrideMessage);
    }

    StubException(ErrorCode errorCode, Throwable cause) {
      super(errorCode, cause);
    }

    StubException(ErrorCode errorCode, String overrideMessage, Throwable cause) {
      super(errorCode, overrideMessage, cause);
    }

    StubException(ErrorCode errorCode, Object[] args) {
      super(errorCode, args);
    }

    StubException(ErrorCode errorCode, String overrideMessage, Object[] args) {
      super(errorCode, overrideMessage, args);
    }

    StubException(ErrorCode errorCode, Object[] args, Throwable cause) {
      super(errorCode, args, cause);
    }

    StubException(ErrorCode errorCode, String overrideMessage, Object[] args, Throwable cause) {
      super(errorCode, overrideMessage, args, cause);
    }

    @Override
    protected void validateHttpStatus(ErrorCode errorCode) {

    }
  }

  @Test
  @DisplayName("getErrorCode 返回注入的 ErrorCode 实例")
  void getErrorCode_returnsInjectedCode() {
    StubException ex = new StubException(testCode);
    assertSame(testCode, ex.getErrorCode());
  }

  @Test
  @DisplayName("getCode 委托给 errorCode.code()")
  void getCode_delegatesToErrorCode() {
    StubException ex = new StubException(testCode);
    assertEquals("TST-0001", ex.getCode());
  }

  @Test
  @DisplayName("getHttpStatus 委托给 errorCode.httpStatus()")
  void getHttpStatus_delegatesToErrorCode() {
    StubException ex = new StubException(testCode);
    assertEquals(400, ex.getHttpStatus());
  }

  @Test
  @DisplayName("getMessage 使用 overrideMessage")
  void getMessage_usesOverrideMessage() {
    StubException ex = new StubException(testCode, "自定义消息");
    assertEquals("自定义消息", ex.getMessage());
  }

  @Test
  @DisplayName("getMessage 回落到 errorCode.messageKey()")
  void getMessage_fallsBackToErrorCodeMessageKey() {
    StubException ex = new StubException(testCode);
    assertEquals("test.error", ex.getMessage());
  }

  @Test
  @DisplayName("构造器 null errorCode 抛 AssertionError")
  void constructor_nullErrorCode_throws() {
    AssertionError ex = assertThrows(AssertionError.class, () -> new StubException(null));
    assertTrue(ex.getMessage().contains("errorCode"));
  }

  @Test
  @DisplayName("构造器 with cause 传播 cause")
  void constructor_withCause_causeIsPropagated() {
    Throwable cause = new RuntimeException("底层原因");
    StubException ex = new StubException(testCode, cause);
    assertSame(cause, ex.getCause());
  }

  @Test
  @DisplayName("构造器 with args 返回 args")
  void constructor_withArgs_argsIsStored() {
    Object[] args = new Object[] {"arg1", 42};
    StubException ex = new StubException(testCode, args);
    assertArrayEquals(args, ex.getArgs());
  }

  @Test
  @DisplayName("构造器 with args + overrideMessage 两者都存储")
  void constructor_withArgsAndOverrideMessage_bothStored() {
    Object[] args = new Object[] {"arg1"};
    StubException ex = new StubException(testCode, "override", args);
    assertEquals("override", ex.getMessage());
    assertArrayEquals(args, ex.getArgs());
  }

  @Test
  @DisplayName("构造器 with args + cause 两者都存储")
  void constructor_withArgsAndCause_bothStored() {
    Object[] args = new Object[] {"arg1"};
    Throwable cause = new RuntimeException("cause");
    StubException ex = new StubException(testCode, args, cause);
    assertArrayEquals(args, ex.getArgs());
    assertSame(cause, ex.getCause());
  }

  @Test
  @DisplayName("构造器 with overrideMessage + args + cause 全参存储")
  void constructor_withOverrideMessageAndArgsAndCause_allStored() {
    Object[] args = new Object[] {"arg1"};
    Throwable cause = new RuntimeException("cause");
    StubException ex = new StubException(testCode, "override", args, cause);
    assertEquals("override", ex.getMessage());
    assertArrayEquals(args, ex.getArgs());
    assertSame(cause, ex.getCause());
  }
}
