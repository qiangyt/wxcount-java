/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetCronException;
import java.util.regex.Pattern;

public final class CronValidator {

  private static final Pattern FIELD_PATTERN =
      Pattern.compile(
          "^[\\*/]|"
              + "^\\d+([,-]\\d+)*(/\\d+)?|"
              + "^([A-Z]{3})([,-][A-Z]{3})*(/\\d+)?$"
          );

  private CronValidator() {}

  public static void validate(String cron) {
    if (cron == null || cron.isBlank()) {
      return;
    }
    String trimmed = cron.trim();
    String[] fields = trimmed.split("\\s+");
    if (fields.length != 6) {
      throw new HatchetCronException(
          "invalid cron expression: '" + cron + "' (expected 6 fields, got " + fields.length + ")");
    }
    for (String field : fields) {
      if (!FIELD_PATTERN.matcher(field).find()) {
        throw new HatchetCronException("invalid cron field: '" + field + "' in '" + cron + "'");
      }
    }
  }
}
