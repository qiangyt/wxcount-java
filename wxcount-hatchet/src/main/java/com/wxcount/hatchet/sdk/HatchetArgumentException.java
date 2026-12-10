/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.common.exception.BadRequestException;

public final class HatchetArgumentException extends BadRequestException {

  private static final long serialVersionUID = 1L;

  public HatchetArgumentException(String message) {
    super(HatchetErrorCode.ARGUMENT_INVALID, message);
  }

  public HatchetArgumentException(String message, Throwable cause) {
    super(HatchetErrorCode.ARGUMENT_INVALID, message, cause);
  }
}
