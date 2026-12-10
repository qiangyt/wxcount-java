/*
 * Copyright (c) 2026 Yiting Qiang Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse.ir;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BadRequestException;

public enum BlockType {

  TITLE,

  TEXT,

  TABLE,

  FIGURE,

  FORMULA,

  FOOTNOTE,

  LIST_ITEM;

  @JsonCreator
  public static BlockType fromString(String value) {
    if (value == null || value.isBlank()) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT, "BlockType must not be null/blank");
    }
    String normalized = toUpperSnake(value.trim());
    try {
      return valueOf(normalized);
    } catch (IllegalArgumentException e) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT, "Invalid BlockType: " + value, e);
    }
  }

  public static String toUpperSnake(String input) {
    StringBuilder sb = new StringBuilder(input.length() + 4);
    for (int i = 0; i < input.length(); i++) {
      char c = input.charAt(i);

      if (i > 0 && Character.isUpperCase(c) && Character.isLowerCase(input.charAt(i - 1))) {
        sb.append('_');
      }
      sb.append(Character.toUpperCase(c));
    }
    return sb.toString();
  }
}
