/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;

public class UnprocessableEntityException extends BusinessException {

  public UnprocessableEntityException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public UnprocessableEntityException(ErrorCode errorCode) {
    super(errorCode);
  }

  public UnprocessableEntityException(ErrorCode errorCode, String overrideMessage) {
    super(errorCode, overrideMessage);
  }

  public UnprocessableEntityException(ErrorCode errorCode, Throwable cause) {
    super(errorCode, cause);
  }

  public UnprocessableEntityException(
      ErrorCode errorCode, String overrideMessage, Throwable cause) {
    super(errorCode, overrideMessage, cause);
  }

  @Override
  protected void validateHttpStatus(ErrorCode errorCode) {
    requireExactHttpStatus(errorCode, 422);
  }
}
