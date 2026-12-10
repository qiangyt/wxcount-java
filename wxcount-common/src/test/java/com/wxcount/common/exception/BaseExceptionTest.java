/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("BaseException abstract root")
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
  @DisplayName("getErrorCode returns the injected ErrorCode instance")
  void getErrorCode_returnsInjectedCode() {
    StubException ex = new StubException(testCode);
    assertSame(testCode, ex.getErrorCode());
  }

  @Test
  @DisplayName("getCode delegates to errorCode.code()")
  void getCode_delegatesToErrorCode() {
    StubException ex = new StubException(testCode);
    assertEquals("TST-0001", ex.getCode());
  }

  @Test
  @DisplayName("getHttpStatus delegates to errorCode.httpStatus()")
  void getHttpStatus_delegatesToErrorCode() {
    StubException ex = new StubException(testCode);
    assertEquals(400, ex.getHttpStatus());
  }

  @Test
  @DisplayName("getMessage uses overrideMessage")
  void getMessage_usesOverrideMessage() {
    StubException ex = new StubException(testCode, "custom message");
    assertEquals("custom message", ex.getMessage());
  }

  @Test
  @DisplayName("getMessage falls back to errorCode.messageKey()")
  void getMessage_fallsBackToErrorCodeMessageKey() {
    StubException ex = new StubException(testCode);
    assertEquals("test.error", ex.getMessage());
  }

  @Test
  @DisplayName("constructor with null errorCode throws AssertionError")
  void constructor_nullErrorCode_throws() {
    AssertionError ex = assertThrows(AssertionError.class, () -> new StubException(null));
    assertTrue(ex.getMessage().contains("errorCode"));
  }

  @Test
  @DisplayName("constructor with cause propagates the cause")
  void constructor_withCause_causeIsPropagated() {
    Throwable cause = new RuntimeException("root cause");
    StubException ex = new StubException(testCode, cause);
    assertSame(cause, ex.getCause());
  }

  @Test
  @DisplayName("constructor with args returns the args")
  void constructor_withArgs_argsIsStored() {
    Object[] args = new Object[] {"arg1", 42};
    StubException ex = new StubException(testCode, args);
    assertArrayEquals(args, ex.getArgs());
  }

  @Test
  @DisplayName("constructor with args + overrideMessage stores both")
  void constructor_withArgsAndOverrideMessage_bothStored() {
    Object[] args = new Object[] {"arg1"};
    StubException ex = new StubException(testCode, "override", args);
    assertEquals("override", ex.getMessage());
    assertArrayEquals(args, ex.getArgs());
  }

  @Test
  @DisplayName("constructor with args + cause stores both")
  void constructor_withArgsAndCause_bothStored() {
    Object[] args = new Object[] {"arg1"};
    Throwable cause = new RuntimeException("cause");
    StubException ex = new StubException(testCode, args, cause);
    assertArrayEquals(args, ex.getArgs());
    assertSame(cause, ex.getCause());
  }

  @Test
  @DisplayName("constructor with overrideMessage + args + cause stores all")
  void constructor_withOverrideMessageAndArgsAndCause_allStored() {
    Object[] args = new Object[] {"arg1"};
    Throwable cause = new RuntimeException("cause");
    StubException ex = new StubException(testCode, "override", args, cause);
    assertEquals("override", ex.getMessage());
    assertArrayEquals(args, ex.getArgs());
    assertSame(cause, ex.getCause());
  }

  private ErrorCode codeWithStatus(int status) {
    return new ErrorCode() {
      @Override
      public String code() {
        return "TST-0002";
      }

      @Override
      public String messageKey() {
        return "test.error.status";
      }

      @Override
      public int httpStatus() {
        return status;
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
  }

  @Test
  @DisplayName("requireExactHttpStatus: matched status passes; mismatched throws AssertionError")
  void requireExactHttpStatus_matchedAndMismatched() {

    BaseException.requireExactHttpStatus(codeWithStatus(404), 404);

    AssertionError ex =
        assertThrows(
            AssertionError.class,
            () -> BaseException.requireExactHttpStatus(codeWithStatus(500), 404));
    assertTrue(ex.getMessage().contains("404"), "message contains expected");
    assertTrue(ex.getMessage().contains("500"), "message contains actual");
  }

  @Test
  @DisplayName("requireHttpStatusInRange: in-range passes; below-min and above-max throw")
  void requireHttpStatusInRange_allBranches() {

    BaseException.requireHttpStatusInRange(codeWithStatus(404), 400, 499);

    assertThrows(
        AssertionError.class,
        () -> BaseException.requireHttpStatusInRange(codeWithStatus(399), 400, 499));

    assertThrows(
        AssertionError.class,
        () -> BaseException.requireHttpStatusInRange(codeWithStatus(500), 400, 499));
  }
}
