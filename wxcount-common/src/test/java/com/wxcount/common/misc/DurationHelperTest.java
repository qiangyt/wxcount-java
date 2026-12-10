package com.wxcount.common.misc;

import java.time.Duration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DurationHelperTest {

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
  void testClassCanBeLoaded() {

    Class<?> clazz = DurationHelper.class;
    assertNotNull(clazz);
  }
}
