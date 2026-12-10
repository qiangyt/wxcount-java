/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.rest;

import com.wxcount.common.error.ErrorCode;

public record RemoteErrorCode(String code, String messageKey, int httpStatus) implements ErrorCode {

  @Override
  public String code() {
    return code;
  }

  @Override
  public String modulePrefix() {

    return "REMOTE";
  }

  @Override
  public int sequence() {
    return 0;
  }
}
