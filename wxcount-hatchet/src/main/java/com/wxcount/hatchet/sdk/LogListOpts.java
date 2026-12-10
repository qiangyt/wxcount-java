/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public record LogListOpts(
    Integer limit,
    String since,
    String until,
    String search,
    List<LogLevel> levels,
    LogOrderByDirection orderByDirection,
    Integer attempt) {

  public enum LogLevel {
    DEBUG,
    INFO,
    WARN,
    ERROR
  }

  public enum LogOrderByDirection {
    ASC,
    DESC
  }
}
