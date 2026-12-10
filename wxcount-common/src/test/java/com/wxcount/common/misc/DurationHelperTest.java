/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DurationHelperTest {

  @Test
  @DisplayName(
      "elapsedMillis: elapsed time consistent with the nanoTime start point (>= 0, error << 1s)")
  void testElapsedMillis() {
    long start = System.nanoTime();

    long deadlineNanos = System.nanoTime() + 5_000_000L;
    while (System.nanoTime() < deadlineNanos) {

    }
    long elapsed = DurationHelper.elapsedMillis(start);

    assertTrue(elapsed >= 0, "elapsed must be non-negative");
    assertTrue(elapsed < 1000, "a 5ms operation cannot exceed 1s, actual=" + elapsed + "ms");
  }

  @Test
  @DisplayName(
      "elapsedMillis: startNanos=0 (unix epoch initial value) -> a very large but finite long (does not throw)")
  void testElapsedMillis_fromZeroStart() {
    long elapsed = DurationHelper.elapsedMillis(0L);

    assertTrue(elapsed > 0, "elapsed from 0 is very large (from the unix epoch until now)");

    assertTrue(elapsed < 10L * 365 * 86400 * 1000, "within 10 years");
  }

  @Test
  void testParseSeconds() {
    Duration d = DurationHelper.parse("10s");
    assertNotNull(d);
    assertEquals(10, d.getSeconds());
  }

  @Test
  void testParseMinutes() {
    Duration d = DurationHelper.parse("5m");
    assertNotNull(d);
    assertEquals(300, d.getSeconds());
  }

  @Test
  void testParseHours() {
    Duration d = DurationHelper.parse("2h");
    assertNotNull(d);
    assertEquals(7200, d.getSeconds());
  }

  @Test
  void testParseDays() {
    Duration d = DurationHelper.parse("1d");
    assertNotNull(d);
    assertEquals(86400, d.getSeconds());
  }

  @Test
  void testParseWeeks() {
    Duration d = DurationHelper.parse("1w");
    assertNotNull(d);
  }

  @Test
  void testParseNull() {
    assertNull(DurationHelper.parse(null));
  }

  @Test
  void testParseBlank() {
    assertNull(DurationHelper.parse("   "));
  }

  @Test
  void testParseStandardFormat() {
    Duration d = DurationHelper.parse("PT10S");
    assertNotNull(d);
    assertEquals(10, d.getSeconds());
  }

  @Test
  void testParseNonDigitStart_returnsParse() {

    Duration d = DurationHelper.parse("PT1H30M");
    assertNotNull(d);
    assertEquals(5400, d.getSeconds());
  }

  @Test
  @DisplayName(
      "parse combined units (1h30m10s): while loop accumulates segment by segment over multiple iterations (case-insensitive)")
  void testParseCombinedUnits_accumulatesAndCaseInsensitive() {

    assertEquals(5410, DurationHelper.parse("1h30m10s").getSeconds());
    assertEquals(5410, DurationHelper.parse("1H30M10S").getSeconds());

    assertEquals(42 * 86400L, DurationHelper.parse("5w7d").getSeconds());
  }

  @Test
  void testClassCanBeLoaded() {

    Class<?> clazz = DurationHelper.class;
    assertNotNull(clazz);
  }
}
