/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BadRequestException;
import java.time.Duration;
import java.time.Instant;
import java.time.Period;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DurationHelper {

  private DurationHelper() {}

  private static final Pattern PERIOD_PATTERN = Pattern.compile("([0-9]+)([smhdw])");

  @SuppressWarnings({"PMD.CyclomaticComplexity", "PMD.NonExhaustiveSwitch"})
  public static Duration parse(String text) {
    if (StringHelper.isBlank(text)) {
      return null;
    }

    if (!Character.isDigit(text.charAt(0))) {
      return Duration.parse(text);
    }

    String lower = text.toLowerCase(Locale.ENGLISH);

    Matcher matcher = PERIOD_PATTERN.matcher(lower);
    Instant i = Instant.EPOCH;
    while (matcher.find()) {
      int num = Integer.parseInt(matcher.group(1));
      String typ = matcher.group(2);
      switch (typ) {
        case "s":
          i = i.plus(Duration.ofSeconds(num));
          break;
        case "m":
          i = i.plus(Duration.ofMinutes(num));
          break;
        case "h":
          i = i.plus(Duration.ofHours(num));
          break;
        case "d":
          i = i.plus(Duration.ofDays(num));
          break;
        case "w":
          i = i.plus(Period.ofWeeks(num));
          break;
        default:

          throw new BadRequestException(
              SystemErrorCode.INVALID_ARGUMENT, "unsupported duration unit: " + typ);
      }
    }

    return Duration.ofMillis(i.toEpochMilli());
  }

  public static long elapsedMillis(long startNanos) {
    return (System.nanoTime() - startNanos) / 1_000_000;
  }
}
