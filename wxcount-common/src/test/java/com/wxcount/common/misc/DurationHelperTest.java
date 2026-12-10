package com.wxcount.common.misc;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DurationHelperTest {

  @Test
  @DisplayName("elapsedMillis：与 nanoTime 起点一致的耗时（>= 0、误差 << 1s）")
  void testElapsedMillis() {
    long start = System.nanoTime();

    long deadlineNanos = System.nanoTime() + 5_000_000L;
    while (System.nanoTime() < deadlineNanos) {

    }
    long elapsed = DurationHelper.elapsedMillis(start);

    assertTrue(elapsed >= 0, "耗时非负");
    assertTrue(elapsed < 1000, "5ms 操作不可能过 1s，实测=" + elapsed + "ms");
  }

  @Test
  @DisplayName("elapsedMillis:startNanos=0 (unix 起步初值) → 非常大但有限长整数（不抛）")
  void testElapsedMillis_fromZeroStart() {
    long elapsed = DurationHelper.elapsedMillis(0L);

    assertTrue(elapsed > 0, "从 0 起算耗时很大（自 unix epoch 至今）");

    assertTrue(elapsed < 10L * 365 * 86400 * 1000, "10 年内");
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
  void testClassCanBeLoaded() {

    Class<?> clazz = DurationHelper.class;
    assertNotNull(clazz);
  }
}
