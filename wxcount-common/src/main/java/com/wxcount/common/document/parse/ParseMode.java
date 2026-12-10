/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.parse;

import com.wxcount.common.document.parse.ir.ParseIR;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BadRequestException;
import java.util.Locale;

public enum ParseMode {

  FLAT,

  HIERARCHICAL;

  public static final ParseMode DEFAULT = FLAT;

  public static ParseMode fromString(String value) {
    if (value == null || value.isBlank()) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT, "ParseMode must not be null/blank");
    }
    try {
      return valueOf(value.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT, "Invalid ParseMode: " + value, e);
    }
  }
}
