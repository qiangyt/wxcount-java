/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.error;

import com.wxcount.common.exception.BadRequestException;
import java.util.regex.Pattern;

public interface ErrorCode {

  Pattern CODE_PATTERN = Pattern.compile("^[A-Z]+-\\d{4}$");

  default String code() {
    return modulePrefix() + "-" + String.format("%04d", sequence());
  }

  String messageKey();

  int httpStatus();

  String modulePrefix();

  int sequence();

  default boolean preserveRawMessage() {
    return false;
  }

  default boolean isValid() {
    return CODE_PATTERN.matcher(code()).matches();
  }

  static boolean isValid(ErrorCode errorCode) {
    return errorCode.isValid();
  }

  static void validate(ErrorCode errorCode) {
    if (!isValid(errorCode)) {
      throw new AssertionError("Invalid code format: " + errorCode.code());
    }
  }

  default String fullCode() {
    return code();
  }
}
