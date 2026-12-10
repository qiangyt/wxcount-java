/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import jakarta.annotation.Nonnull;
import java.time.format.DateTimeFormatter;

public class DateHelper {

  @Nonnull public static final String DAY_PATTERN = "yyyy-MM-dd";

  @Nonnull public static final String TIME_PATTERN = "HH:mm:ss.SSS";

  @Nonnull public static final String RFC3339_PATTERN = "yyyy-MM-dd'T'HH:mm:ss'Z'";

  @Nonnull public static final String DAYTIME_PATTERN = DAY_PATTERN + " " + TIME_PATTERN;

  @Nonnull
  @SuppressWarnings("null")
  public static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern(DAY_PATTERN);

  @Nonnull
  @SuppressWarnings("null")
  public static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern(TIME_PATTERN);

  @Nonnull
  @SuppressWarnings("null")
  public static final DateTimeFormatter RFC3339 = DateTimeFormatter.ofPattern(RFC3339_PATTERN);

  @Nonnull
  @SuppressWarnings("null")
  public static final DateTimeFormatter DAYTIME = DateTimeFormatter.ofPattern(DAYTIME_PATTERN);
}
