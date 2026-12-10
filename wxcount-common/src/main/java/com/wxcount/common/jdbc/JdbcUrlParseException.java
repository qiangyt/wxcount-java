/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.jdbc;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BadRequestException;

public class JdbcUrlParseException extends BadRequestException {

  public JdbcUrlParseException(String message) {
    super(SystemErrorCode.INVALID_ARGUMENT, message);
  }

  public JdbcUrlParseException(String message, Throwable cause) {
    super(SystemErrorCode.INVALID_ARGUMENT, message, cause);
  }
}
