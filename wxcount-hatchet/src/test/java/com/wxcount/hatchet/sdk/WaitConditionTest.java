/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WaitConditionTest {

  @Test
  void sleep_nullDeadline_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> WaitCondition.sleep(null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("deadline");
  }

  @Test
  void sleep_pastDeadline_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> WaitCondition.sleep(Instant.now().minusSeconds(1)))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("deadline");
  }

  @Test
  void sleep_shouldStoreDurationDerivedFromDeadline() {
    Duration fiveMinutes = Duration.ofMinutes(5);
    Instant deadline = Instant.now().plus(fiveMinutes);

    WaitCondition condition = WaitCondition.sleep(deadline);

    assertThat(condition.type()).isEqualTo(WaitCondition.Type.SLEEP);
    assertThat(condition.deadline()).isEqualTo(deadline);

    assertThat(condition.duration())
        .isBetween(fiveMinutes.minusSeconds(1), fiveMinutes.plusSeconds(1));
  }

  @Test
  void sleepFor_shouldStoreOriginalDurationExactly() {
    Duration fiveMinutes = Duration.ofMinutes(5);

    WaitCondition condition = WaitCondition.sleepFor(fiveMinutes);

    assertThat(condition.type()).isEqualTo(WaitCondition.Type.SLEEP);
    assertThat(condition.duration()).isEqualTo(fiveMinutes);
    assertThat(condition.deadline()).isAfter(Instant.now());
    assertThat(condition.deadline()).isBefore(Instant.now().plus(fiveMinutes).plusSeconds(2));
  }

  @Test
  void sleepFor_nullDuration_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> WaitCondition.sleepFor(null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("duration");
  }

  @Test
  void sleepFor_negativeDuration_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> WaitCondition.sleepFor(Duration.ofMinutes(-1)))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("duration");
  }

  @Test
  void sleepFor_zeroDuration_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> WaitCondition.sleepFor(Duration.ZERO))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("duration");
  }

  @Test
  void event_nullKey_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> WaitCondition.event(null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("eventKey");
  }

  @Test
  void event_blankKey_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> WaitCondition.event("  "))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("eventKey");
  }

  @Test
  void event_shouldHaveNullDurationAndDeadline() {
    WaitCondition condition = WaitCondition.event("user:update");

    assertThat(condition.type()).isEqualTo(WaitCondition.Type.EVENT);
    assertThat(condition.eventKey()).isEqualTo("user:update");
    assertThat(condition.deadline()).isNull();
    assertThat(condition.duration()).isNull();
  }

  @Test
  void toString_sleepCondition_shouldRenderSleepBranch() {
    WaitCondition condition = WaitCondition.sleepFor(Duration.ofMinutes(5));

    assertThat(condition.toString()).startsWith("Sleep[").contains("deadline=", "duration=");
  }

  @Test
  void toString_eventCondition_shouldRenderEventBranch() {
    WaitCondition condition = WaitCondition.event("user:update");

    assertThat(condition.toString()).isEqualTo("Event[key=user:update]");
  }
}
