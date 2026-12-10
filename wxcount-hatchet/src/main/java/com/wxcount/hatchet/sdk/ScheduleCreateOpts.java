/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.Map;

public record ScheduleCreateOpts(
    Map<String, Object> input,
    Map<String, String> additionalMetadata,
    String triggerAt,
    Integer priority) {

  public ScheduleCreateOpts(String triggerAt) {
    this(Map.of(), Map.of(), triggerAt, null);
  }
}
