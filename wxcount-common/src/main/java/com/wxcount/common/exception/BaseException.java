/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;

public abstract class BaseException extends RuntimeException {

  private final ErrorCode errorCode;
  private final String overrideMessage;
  private final Object[] args;

  protected BaseException(ErrorCode errorCode) {
    this(errorCode, null, (Object[]) null, null);
  }

  protected BaseException(ErrorCode errorCode, String overrideMessage) {
    this(errorCode, overrideMessage, (Object[]) null, null);
  }

  protected BaseException(ErrorCode errorCode, Throwable cause) {
    this(errorCode, null, (Object[]) null, cause);
  }

  protected BaseException(ErrorCode errorCode, String overrideMessage, Throwable cause) {
    this(errorCode, overrideMessage, (Object[]) null, cause);
  }

  protected BaseException(ErrorCode errorCode, Object[] args) {
    this(errorCode, null, args, null);
  }

  protected BaseException(ErrorCode errorCode, String overrideMessage, Object[] args) {
    this(errorCode, overrideMessage, args, null);
  }

  protected BaseException(ErrorCode errorCode, Object[] args, Throwable cause) {
    this(errorCode, null, args, cause);
  }

  @SuppressWarnings("PMD.ConstructorCallsOverridableMethod")
  protected BaseException(
      ErrorCode errorCode, String overrideMessage, Object[] args, Throwable cause) {
    super(overrideMessage, cause);
    if (errorCode == null) {
      throw new AssertionError("errorCode must not be null");
    }
    validateHttpStatus(errorCode);
    this.errorCode = errorCode;
    this.overrideMessage = overrideMessage;
    this.args = args;
  }

  protected abstract void validateHttpStatus(ErrorCode errorCode);

  protected static void requireExactHttpStatus(ErrorCode errorCode, int expected) {
    if (errorCode.httpStatus() != expected) {
      throw new AssertionError(
          "httpStatus must be " + expected + " but got " + errorCode.httpStatus());
    }
  }

  protected static void requireHttpStatusInRange(ErrorCode errorCode, int min, int max) {
    int status = errorCode.httpStatus();
    if (status < min || status > max) {
      throw new AssertionError("httpStatus must be in [" + min + "," + max + "] but got " + status);
    }
  }

  public ErrorCode getErrorCode() {
    return errorCode;
  }

  public String getCode() {
    return errorCode.code();
  }

  public int getHttpStatus() {
    return errorCode.httpStatus();
  }

  public Object[] getArgs() {
    return args;
  }

  @Override
  public String getMessage() {
    return overrideMessage != null ? overrideMessage : errorCode.messageKey();
  }
}
