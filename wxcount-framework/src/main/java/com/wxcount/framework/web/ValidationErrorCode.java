/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.ErrorCodeRegistry;
import com.wxcount.common.error.StandardErrorCode;

public enum ValidationErrorCode implements StandardErrorCode {
  VALIDATION_FAILED(4000, "wxcount.validation.failed", 400);

  private final int sequence;
  private final String messageKey;
  private final int httpStatus;

  ValidationErrorCode(int sequence, String messageKey, int httpStatus) {
    this.sequence = sequence;
    this.messageKey = messageKey;
    this.httpStatus = httpStatus;
  }

  @Override
  public String modulePrefix() {
    return "WXCOUNT";
  }

  @Override
  public int sequence() {
    return sequence;
  }

  @Override
  public String messageKey() {
    return messageKey;
  }

  @Override
  public int httpStatus() {
    return httpStatus;
  }

  static {
    for (ValidationErrorCode c : values()) {
      ErrorCodeRegistry.register(c);
    }
  }
}
