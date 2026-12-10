/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.DeprecationException;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DeprecationNotifierTest {

  private Clock clock;
  private Instant now;

  @BeforeEach
  void setUp() {
    clock = mock(Clock.class);
    now = Instant.parse("2026-08-01T00:00:00Z");
    when(clock.instant()).thenReturn(now);
  }

  @Test
  void beforeDeprecationStart_shouldBeSilent() {
    DeprecationNotifier notifier = new DeprecationNotifier(clock, Duration.ofDays(7), 0.5);
    Instant deprecationStart = now.plus(Duration.ofDays(30));

    assertThatNoException()
        .isThrownBy(() -> notifier.notice("feature-x", "use feature-y instead", deprecationStart));
  }

  @Test
  void withinWindow_shouldWarnOnly() {
    DeprecationNotifier notifier = new DeprecationNotifier(clock, Duration.ofDays(7), 0.5);
    Instant deprecationStart = now.minus(Duration.ofDays(1));

    assertThatNoException()
        .isThrownBy(() -> notifier.notice("feature-x", "use feature-y instead", deprecationStart));
  }

  @Test
  void afterErrorWindow_shouldRaiseWithProbability() {
    DeprecationNotifier notifier =
        new DeprecationNotifier(clock, Duration.ofDays(7), 1.0);
    Instant deprecationStart = now.minus(Duration.ofDays(10));

    assertThatThrownBy(
            () -> notifier.notice("feature-x", "use feature-y instead", deprecationStart))
        .isInstanceOf(DeprecationException.class)
        .hasMessageContaining("feature-x");
  }

  @Test
  void zeroProbability_shouldNeverRaise() {
    DeprecationNotifier notifier = new DeprecationNotifier(clock, Duration.ofDays(7), 0.0);
    Instant deprecationStart = now.minus(Duration.ofDays(10));

    assertThatNoException()
        .isThrownBy(() -> notifier.notice("feature-x", "use feature-y instead", deprecationStart));
  }

  @Test
  void nullFeature_shouldThrowHatchetArgumentException() {
    DeprecationNotifier notifier = new DeprecationNotifier(clock, Duration.ofDays(7), 0.5);

    assertThatThrownBy(() -> notifier.notice(null, "message", now))
        .isInstanceOf(HatchetArgumentException.class);
  }

  @Test
  void nullMessage_shouldThrowHatchetArgumentException() {
    DeprecationNotifier notifier = new DeprecationNotifier(clock, Duration.ofDays(7), 0.5);

    assertThatThrownBy(() -> notifier.notice("feature-x", null, now))
        .isInstanceOf(HatchetArgumentException.class);
  }

  @Test
  void nullDeprecationStart_shouldThrowHatchetArgumentException() {
    DeprecationNotifier notifier = new DeprecationNotifier(clock, Duration.ofDays(7), 0.5);

    assertThatThrownBy(() -> notifier.notice("feature-x", "message", null))
        .isInstanceOf(HatchetArgumentException.class);
  }
}
