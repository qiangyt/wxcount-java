/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;

public class InternalErrorException extends SystemException {

  public InternalErrorException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public InternalErrorException(ErrorCode errorCode) {
    super(errorCode);
  }

  public InternalErrorException(ErrorCode errorCode, String overrideMessage) {
    super(errorCode, overrideMessage);
  }

  public InternalErrorException(ErrorCode errorCode, String overrideMessage, Object[] args) {
    super(errorCode, overrideMessage, args, null);
  }

  public InternalErrorException(ErrorCode errorCode, Throwable cause) {
    super(errorCode, cause);
  }

  public InternalErrorException(ErrorCode errorCode, String overrideMessage, Throwable cause) {
    super(errorCode, overrideMessage, cause);
  }

  @Override
  protected void validateHttpStatus(ErrorCode errorCode) {
    requireExactHttpStatus(errorCode, 500);
  }
}
