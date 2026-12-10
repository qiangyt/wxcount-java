/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.common.exception.BadRequestException;

public final class HatchetCronException extends BadRequestException {

  private static final long serialVersionUID = 1L;

  public HatchetCronException(String message) {
    super(HatchetErrorCode.CRON_INVALID, message);
  }

  public HatchetCronException(String message, Throwable cause) {
    super(HatchetErrorCode.CRON_INVALID, message, cause);
  }
}
