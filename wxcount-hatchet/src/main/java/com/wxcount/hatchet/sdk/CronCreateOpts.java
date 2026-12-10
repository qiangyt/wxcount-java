/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.Map;

public record CronCreateOpts(
    String cronName,
    String cronExpression,
    Map<String, Object> input,
    Map<String, String> additionalMetadata,
    Integer priority) {

  public CronCreateOpts(String cronName, String cronExpression) {
    this(cronName, cronExpression, Map.of(), Map.of(), null);
  }
}
