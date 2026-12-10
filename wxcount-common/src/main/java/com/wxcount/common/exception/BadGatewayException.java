/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;

public class BadGatewayException extends SystemException {

  public BadGatewayException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public BadGatewayException(ErrorCode errorCode) {
    super(errorCode);
  }

  public BadGatewayException(ErrorCode errorCode, String overrideMessage) {
    super(errorCode, overrideMessage);
  }

  public BadGatewayException(ErrorCode errorCode, Throwable cause) {
    super(errorCode, cause);
  }

  public BadGatewayException(ErrorCode errorCode, String overrideMessage, Throwable cause) {
    super(errorCode, overrideMessage, cause);
  }

  @Override
  protected void validateHttpStatus(ErrorCode errorCode) {
    requireExactHttpStatus(errorCode, 502);
  }
}
