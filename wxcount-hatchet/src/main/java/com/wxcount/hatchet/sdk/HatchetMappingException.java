/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.common.exception.InternalErrorException;

public class HatchetMappingException extends InternalErrorException {

  public HatchetMappingException(String message, Throwable cause) {
    super(HatchetErrorCode.MAPPING_FAILED, message, cause);
  }

  public HatchetMappingException(String message) {
    super(HatchetErrorCode.MAPPING_FAILED, message);
  }
}
