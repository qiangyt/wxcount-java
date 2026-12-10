/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;

public class ForbiddenException extends AuthException {

  public ForbiddenException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public ForbiddenException(ErrorCode errorCode) {
    super(errorCode);
  }

  public ForbiddenException(ErrorCode errorCode, String overrideMessage) {
    super(errorCode, overrideMessage);
  }

  public ForbiddenException(ErrorCode errorCode, Throwable cause) {
    super(errorCode, cause);
  }

  public ForbiddenException(ErrorCode errorCode, String overrideMessage, Throwable cause) {
    super(errorCode, overrideMessage, cause);
  }

  @Override
  protected void validateHttpStatus(ErrorCode errorCode) {
    requireExactHttpStatus(errorCode, 403);
  }
}
