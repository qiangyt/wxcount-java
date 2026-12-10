/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.common.error.ErrorCode;
import com.wxcount.common.error.StandardErrorCode;
import com.wxcount.common.exception.BaseException;
import com.wxcount.common.exception.InternalErrorException;

public final class HatchetStateException extends InternalErrorException {

  private static final long serialVersionUID = 1L;

  public HatchetStateException(String message) {
    super(HatchetErrorCode.STATE_INVALID, message);
  }

  public HatchetStateException(String message, Throwable cause) {
    super(HatchetErrorCode.STATE_INVALID, message, cause);
  }

  public HatchetStateException(StandardErrorCode errorCode, String message) {
    super(errorCode, message);
  }

  public HatchetStateException(StandardErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public HatchetStateException(StandardErrorCode errorCode, String overrideMessage, Object[] args) {
    super(errorCode, overrideMessage, args);
  }

  public HatchetStateException(StandardErrorCode errorCode, String message, Throwable cause) {
    super(errorCode, message, cause);
  }

  @Override
  protected void validateHttpStatus(ErrorCode errorCode) {
    int status = errorCode.httpStatus();
    if (status != 400 && status != 500) {
      throw new AssertionError(
          "httpStatus must be 400 or 500 but got " + status + " for " + errorCode.code());
    }
  }
}
