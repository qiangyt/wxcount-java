/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.jdbc;

public class JdbcUrlParseException extends IllegalArgumentException {

  public JdbcUrlParseException(String message) {
    super(message);
  }

  public JdbcUrlParseException(String message, Throwable cause) {
    super(message, cause);
  }
}
