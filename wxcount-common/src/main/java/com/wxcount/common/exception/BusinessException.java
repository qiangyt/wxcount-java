/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;

public class BusinessException extends BaseException {

  public BusinessException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public BusinessException(ErrorCode errorCode) {
    super(errorCode);
  }

  public BusinessException(ErrorCode errorCode, String overrideMessage) {
    super(errorCode, overrideMessage);
  }

  public BusinessException(ErrorCode errorCode, Throwable cause) {
    super(errorCode, cause);
  }

  public BusinessException(ErrorCode errorCode, String overrideMessage, Throwable cause) {
    super(errorCode, overrideMessage, cause);
  }

  public BusinessException(ErrorCode errorCode, Object[] args, Throwable cause) {
    super(errorCode, null, args, cause);
  }

  public BusinessException(ErrorCode errorCode, String overrideMessage, Object[] args) {
    super(errorCode, overrideMessage, args);
  }

  public BusinessException(
      ErrorCode errorCode, String overrideMessage, Object[] args, Throwable cause) {
    super(errorCode, overrideMessage, args, cause);
  }

  @Override
  protected void validateHttpStatus(ErrorCode errorCode) {
    requireHttpStatusInRange(errorCode, 400, 499);
  }
}
