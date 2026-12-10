/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;

public class ServiceUnavailableException extends SystemException {

  public ServiceUnavailableException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public ServiceUnavailableException(ErrorCode errorCode) {
    super(errorCode);
  }

  public ServiceUnavailableException(ErrorCode errorCode, String overrideMessage) {
    super(errorCode, overrideMessage);
  }

  public ServiceUnavailableException(ErrorCode errorCode, Throwable cause) {
    super(errorCode, cause);
  }

  public ServiceUnavailableException(ErrorCode errorCode, String overrideMessage, Throwable cause) {
    super(errorCode, overrideMessage, cause);
  }

  @Override
  protected void validateHttpStatus(ErrorCode errorCode) {
    requireExactHttpStatus(errorCode, 503);
  }
}
