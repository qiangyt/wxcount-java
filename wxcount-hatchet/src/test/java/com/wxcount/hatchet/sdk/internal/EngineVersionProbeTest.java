/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetStateException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EngineVersionProbeTest {

  @Test
  void v0_80_shouldSupportDurableEvictionAndSlotConfig() {
    EngineVersionProbe probe = new EngineVersionProbe("v0.80.0");

    assertThat(probe.supportsDurableEviction()).isTrue();
    assertThat(probe.supportsSlotConfig()).isTrue();
    assertThat(probe.supportsObservability()).isFalse();
  }

  @Test
  void v0_78_shouldNotSupportDurableEvictionOrSlotConfig() {
    EngineVersionProbe probe = new EngineVersionProbe("v0.78.0");

    assertThat(probe.supportsDurableEviction()).isFalse();
    assertThat(probe.supportsSlotConfig()).isFalse();
    assertThat(probe.supportsObservability()).isFalse();
  }

  @Test
  void v0_82_shouldSupportObservability() {
    EngineVersionProbe probe = new EngineVersionProbe("v0.82.0");

    assertThat(probe.supportsObservability()).isTrue();
    assertThat(probe.supportsDurableEviction()).isTrue();
    assertThat(probe.supportsSlotConfig()).isTrue();
  }

  @Test
  void v0_78_23_shouldSupportSlotConfig() {
    EngineVersionProbe probe = new EngineVersionProbe("v0.78.23");

    assertThat(probe.supportsSlotConfig()).isTrue();
    assertThat(probe.supportsDurableEviction()).isFalse();
  }

  @Test
  void unparseableVersion_shouldThrowHatchetStateException() {
    assertThatThrownBy(() -> new EngineVersionProbe("not-a-version"))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("unparseable engine version");
  }

  @Test
  void nullVersion_shouldThrowHatchetStateException() {
    assertThatThrownBy(() -> new EngineVersionProbe(null))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("engine version must not be null");
  }

  @Test
  void emptyVersion_shouldThrowHatchetStateException() {
    assertThatThrownBy(() -> new EngineVersionProbe(""))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("engine version must not be null or blank");
  }

  @Test
  @org.junit.jupiter.api.DisplayName(
      "debug enabled: the constructor-time debug log block runs and behavior is unchanged (line coverage pinned -- otherwise coverage drifts with the JVM log level)")
  void constructor_debugEnabled_logsAndParsesNormally() {
    ch.qos.logback.classic.Logger logger =
        (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(EngineVersionProbe.class);
    ch.qos.logback.classic.Level original = logger.getLevel();
    logger.setLevel(ch.qos.logback.classic.Level.DEBUG);
    try {
      EngineVersionProbe probe = new EngineVersionProbe("v0.80.0");

      assertThat(probe.supportsDurableEviction()).isTrue();
      assertThat(probe.supportsSlotConfig()).isTrue();
    } finally {
      logger.setLevel(original);
    }
  }
}
