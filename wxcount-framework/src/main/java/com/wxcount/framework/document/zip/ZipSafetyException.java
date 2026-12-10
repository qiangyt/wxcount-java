/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.zip;

import com.wxcount.common.error.ErrorCode;
import com.wxcount.common.exception.BusinessException;

public class ZipSafetyException extends BusinessException {

  private static final long serialVersionUID = 1L;

  public ZipSafetyException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public ZipSafetyException(ErrorCode errorCode, Object[] args, Throwable cause) {
    super(errorCode, args, cause);
  }
}
