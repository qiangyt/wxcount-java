/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;

public class GatewayTimeoutException extends SystemException {

  public GatewayTimeoutException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public GatewayTimeoutException(ErrorCode errorCode) {
    super(errorCode);
  }

  public GatewayTimeoutException(ErrorCode errorCode, String overrideMessage) {
    super(errorCode, overrideMessage);
  }

  public GatewayTimeoutException(ErrorCode errorCode, Throwable cause) {
    super(errorCode, cause);
  }

  public GatewayTimeoutException(ErrorCode errorCode, String overrideMessage, Throwable cause) {
    super(errorCode, overrideMessage, cause);
  }

  @Override
  protected void validateHttpStatus(ErrorCode errorCode) {
    requireExactHttpStatus(errorCode, 504);
  }
}
