/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class HatchetDurations {

  private static final Pattern WORD_FORM =
      Pattern.compile(
          "^(\\d+(?:\\.\\d+)?)\\s*(SECOND|MINUTE|HOUR|DAY|WEEK|MONTH|YEAR)S?$",
          Pattern.CASE_INSENSITIVE);

  private static final Pattern GO_TOKEN = Pattern.compile("(\\d+(?:\\.\\d+)?)(h|ms|m|s)");

  private static final Pattern LEGACY_FORM = Pattern.compile("^(\\d+)([dwy])$");

  private HatchetDurations() {}

  public static long parseSeconds(String window) {
    if (window == null || window.isBlank()) {
      throw new HatchetArgumentException("window must not be null or blank");
    }
    String trimmed = window.trim();
    Double seconds = tryWordForm(trimmed);
    if (seconds == null) {
      seconds = tryGoDurationForm(trimmed);
    }
    if (seconds == null) {
      seconds = tryLegacyForm(trimmed);
    }
    if (seconds == null) {
      throw new HatchetArgumentException(
          "unrecognized hatchet window duration string: '" + window + "'");
    }
    return Math.round(seconds);
  }

  private static Double tryWordForm(String window) {
    Matcher matcher = WORD_FORM.matcher(window);
    if (!matcher.matches()) {
      return null;
    }
    double amount = Double.parseDouble(matcher.group(1));
    return amount * wordUnitSeconds(matcher.group(2).toUpperCase(Locale.ROOT));
  }

  private static long wordUnitSeconds(String unit) {
    return switch (unit) {
      case "SECOND" -> 1L;
      case "MINUTE" -> 60L;
      case "HOUR" -> 3600L;
      case "DAY" -> 86_400L;
      case "WEEK" -> 604_800L;
      case "MONTH" -> 2_592_000L;
      case "YEAR" -> 31_557_600L;
      default -> throw new HatchetArgumentException("unknown window unit: " + unit);
    };
  }

  private static Double tryGoDurationForm(String window) {
    Matcher matcher = GO_TOKEN.matcher(window);
    int position = 0;
    int lastUnitRank = Integer.MAX_VALUE;
    double seconds = 0;
    while (matcher.find(position)) {
      if (matcher.start() != position) {
        return null;
      }
      int rank = unitRank(matcher.group(2));
      if (rank >= lastUnitRank) {
        return null;
      }
      lastUnitRank = rank;
      double amount = Double.parseDouble(matcher.group(1));
      seconds += amount * unitMultiplier(matcher.group(2));
      position = matcher.end();
    }
    if (position != window.length()) {
      return null;
    }
    return seconds;
  }

  private static int unitRank(String unit) {
    return switch (unit) {
      case "h" -> 3;
      case "m" -> 2;
      case "s" -> 1;
      default -> 0;
    };
  }

  private static double unitMultiplier(String unit) {
    return switch (unit) {
      case "h" -> 3600d;
      case "m" -> 60d;
      case "s" -> 1d;
      default -> 0.001d;
    };
  }

  private static Double tryLegacyForm(String window) {
    Matcher matcher = LEGACY_FORM.matcher(window);
    if (!matcher.matches()) {
      return null;
    }
    long amount = Long.parseLong(matcher.group(1));
    return (double) (amount * legacyUnitSeconds(matcher.group(2)));
  }

  private static long legacyUnitSeconds(String unit) {
    return switch (unit) {
      case "d" -> 86_400L;
      case "w" -> 604_800L;
      default -> 31_557_600L;
    };
  }
}
