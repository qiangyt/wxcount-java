/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;

public class UnauthorizedException extends AuthException {

  public UnauthorizedException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public UnauthorizedException(ErrorCode errorCode) {
    super(errorCode);
  }

  public UnauthorizedException(ErrorCode errorCode, String overrideMessage) {
    super(errorCode, overrideMessage);
  }

  public UnauthorizedException(ErrorCode errorCode, Throwable cause) {
    super(errorCode, cause);
  }

  public UnauthorizedException(ErrorCode errorCode, String overrideMessage, Throwable cause) {
    super(errorCode, overrideMessage, cause);
  }

  @Override
  protected void validateHttpStatus(ErrorCode errorCode) {
    requireExactHttpStatus(errorCode, 401);
  }
}
