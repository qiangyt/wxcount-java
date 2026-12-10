/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DateHelperTest {

  @Test
  void testDayPattern() {
    assertEquals("yyyy-MM-dd", DateHelper.DAY_PATTERN);
  }

  @Test
  void testTimePattern() {
    assertEquals("HH:mm:ss.SSS", DateHelper.TIME_PATTERN);
  }

  @Test
  void testRfc3339Pattern() {
    assertEquals("yyyy-MM-dd'T'HH:mm:ss'Z'", DateHelper.RFC3339_PATTERN);
  }

  @Test
  void testDayTimePattern() {
    assertEquals("yyyy-MM-dd HH:mm:ss.SSS", DateHelper.DAYTIME_PATTERN);
  }

  @Test
  void testDayFormatter() {
    LocalDate date = LocalDate.of(2026, 8, 31);
    String formatted = DateHelper.DAY.format(date);
    assertEquals("2026-08-31", formatted);
  }

  @Test
  void testTimeFormatter() {
    LocalTime time = LocalTime.of(14, 30, 45, 123456789);
    String formatted = DateHelper.TIME.format(time);
    assertEquals("14:30:45.123", formatted);
  }

  @Test
  void testRfc3339Formatter() {
    ZonedDateTime dateTime = ZonedDateTime.parse("2026-08-31T14:30:45Z");
    String formatted = DateHelper.RFC3339.format(dateTime);
    assertEquals("2026-08-31T14:30:45Z", formatted);
  }

  @Test
  void testDayTimeFormatter() {
    java.time.LocalDateTime dateTime =
        java.time.LocalDateTime.of(2026, 8, 31, 14, 30, 45, 123456789);
    String formatted = DateHelper.DAYTIME.format(dateTime);
    assertEquals("2026-08-31 14:30:45.123", formatted);
  }
}
