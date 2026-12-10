/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;

public class AuthException extends BusinessException {

  public AuthException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public AuthException(ErrorCode errorCode) {
    super(errorCode);
  }

  public AuthException(ErrorCode errorCode, String overrideMessage) {
    super(errorCode, overrideMessage);
  }

  public AuthException(ErrorCode errorCode, Throwable cause) {
    super(errorCode, cause);
  }

  public AuthException(ErrorCode errorCode, String overrideMessage, Throwable cause) {
    super(errorCode, overrideMessage, cause);
  }

  @Override
  protected void validateHttpStatus(ErrorCode errorCode) {
    int status = errorCode.httpStatus();
    if (status != 401 && status != 403) {
      throw new AssertionError("AuthException requires httpStatus 401 or 403 but got " + status);
    }
  }
}
