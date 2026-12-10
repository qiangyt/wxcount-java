/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;

public class RateLimitException extends BusinessException {

  public RateLimitException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public RateLimitException(ErrorCode errorCode) {
    super(errorCode);
  }

  public RateLimitException(ErrorCode errorCode, String overrideMessage) {
    super(errorCode, overrideMessage);
  }

  public RateLimitException(ErrorCode errorCode, Throwable cause) {
    super(errorCode, cause);
  }

  public RateLimitException(ErrorCode errorCode, String overrideMessage, Throwable cause) {
    super(errorCode, overrideMessage, cause);
  }

  @Override
  protected void validateHttpStatus(ErrorCode errorCode) {
    requireExactHttpStatus(errorCode, 429);
  }
}
