/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;

public class BadRequestException extends BusinessException {

  public BadRequestException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public BadRequestException(ErrorCode errorCode) {
    super(errorCode);
  }

  public BadRequestException(ErrorCode errorCode, String overrideMessage) {
    super(errorCode, overrideMessage);
  }

  public BadRequestException(ErrorCode errorCode, Throwable cause) {
    super(errorCode, cause);
  }

  public BadRequestException(ErrorCode errorCode, String overrideMessage, Throwable cause) {
    super(errorCode, overrideMessage, cause);
  }

  public BadRequestException(ErrorCode errorCode, String overrideMessage, Object[] args) {
    super(errorCode, overrideMessage, args);
  }

  public BadRequestException(
      ErrorCode errorCode, String overrideMessage, Object[] args, Throwable cause) {
    super(errorCode, overrideMessage, args, cause);
  }

  @Override
  protected void validateHttpStatus(ErrorCode errorCode) {
    requireExactHttpStatus(errorCode, 400);
  }
}
