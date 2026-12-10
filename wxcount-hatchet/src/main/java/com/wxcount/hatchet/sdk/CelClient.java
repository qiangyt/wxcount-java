/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public interface CelClient {

  CelDebugResultDto debug(String expression, String input, String metadata, String payload);

  @SuppressWarnings("javachecker:guard_log")
  default CelDebugResultDto debug(String expression, String input) {
    return debug(expression, input, null, null);
  }
}
