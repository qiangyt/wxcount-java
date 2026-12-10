/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.error;

public interface StandardErrorCode extends ErrorCode {

  @Override
  default String code() {
    return modulePrefix() + "-" + String.format("%04d", sequence());
  }
}
