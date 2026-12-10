/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.error;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.wxcount.common.exception.BaseException;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(String code, String message, String messageKey, Object[] args) {

  public static ErrorResponse of(BaseException ex) {
    return new ErrorResponse(
        ex.getCode(), ex.getMessage(), ex.getErrorCode().messageKey(), ex.getArgs());
  }
}
