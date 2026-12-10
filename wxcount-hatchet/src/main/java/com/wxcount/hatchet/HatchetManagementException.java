/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.InternalErrorException;

public class HatchetManagementException extends InternalErrorException {

  private static final long serialVersionUID = 1L;

  private final Integer status;

  public HatchetManagementException(String message) {
    this(message, null, null);
  }

  public HatchetManagementException(String message, Throwable cause) {
    this(message, null, cause);
  }

  public HatchetManagementException(String message, Integer status) {
    this(message, status, null);
  }

  public HatchetManagementException(String message, Integer status, Throwable cause) {
    super(SystemErrorCode.INTERNAL_ERROR, message, cause);
    this.status = status;
  }

  public Integer getStatus() {
    return status;
  }

  public static boolean isNotFound(HatchetManagementException e) {
    return e.getStatus() != null && e.getStatus() == 404;
  }
}
