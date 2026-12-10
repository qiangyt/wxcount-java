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
      throw new BadRequestException(SystemErrorCode.INVALID_ARGUMENT, "ParseMode 不能为 null/空白");
    }
    try {
      return valueOf(value.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw new BadRequestException(SystemErrorCode.INVALID_ARGUMENT, "非法 ParseMode: " + value, e);
    }
  }
}
