/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BusinessException;

final class RequestBodyTooLargeException extends BusinessException {

  RequestBodyTooLargeException(String message) {
    super(SystemErrorCode.INVALID_ARGUMENT, message);
  }
}
