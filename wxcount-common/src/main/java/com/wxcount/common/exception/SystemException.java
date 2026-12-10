/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;

public class SystemException extends BaseException {

  public SystemException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public SystemException(ErrorCode errorCode) {
    super(errorCode);
  }

  public SystemException(ErrorCode errorCode, String overrideMessage) {
    super(errorCode, overrideMessage);
  }

  public SystemException(ErrorCode errorCode, Throwable cause) {
    super(errorCode, cause);
  }

  public SystemException(ErrorCode errorCode, String overrideMessage, Throwable cause) {
    super(errorCode, overrideMessage, cause);
  }

  public SystemException(ErrorCode errorCode, Object[] args, Throwable cause) {
    super(errorCode, null, args, cause);
  }

  public SystemException(
      ErrorCode errorCode, String overrideMessage, Object[] args, Throwable cause) {
    super(errorCode, overrideMessage, args, cause);
  }

  @Override
  protected void validateHttpStatus(ErrorCode errorCode) {
    requireHttpStatusInRange(errorCode, 500, 599);
  }
}
