/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.common.exception.ConflictException;

public final class HatchetRunEvictedException extends ConflictException {

  private static final long serialVersionUID = 1L;

  public HatchetRunEvictedException(String message) {
    super(HatchetErrorCode.RUN_EVICTED, message);
  }

  public HatchetRunEvictedException(String message, Throwable cause) {
    super(HatchetErrorCode.RUN_EVICTED, message, cause);
  }
}
