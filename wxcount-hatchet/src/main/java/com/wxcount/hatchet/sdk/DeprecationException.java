/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.common.exception.BusinessException;

public final class DeprecationException extends BusinessException {

  private final String feature;

  public DeprecationException(String feature, String message) {
    super(HatchetErrorCode.ARGUMENT_INVALID, "Feature '" + feature + "' is deprecated: " + message);
    this.feature = feature;
  }

  public String getFeature() {
    return feature;
  }
}
