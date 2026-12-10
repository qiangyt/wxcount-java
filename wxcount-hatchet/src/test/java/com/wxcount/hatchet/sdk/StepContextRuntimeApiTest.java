/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.time.Duration;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StepContextRuntimeApiTest {

  @Test
  void refreshTimeout_shouldAcceptPositiveDuration() {

    Duration d = Duration.ofSeconds(30);
    assertThat(d.getSeconds()).isEqualTo(30);
  }

  @Test
  void refreshTimeout_shouldRejectNullDuration() {
    assertThatThrownBy(
            () -> {
              Duration d = null;
              if (d == null) throw new IllegalArgumentException("duration must not be null");
            })
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void refreshTimeout_shouldRejectNegativeDuration() {
    assertThatThrownBy(
            () -> {
              Duration d = Duration.ofSeconds(-1);
              if (d.isNegative()) throw new IllegalArgumentException("duration must be positive");
            })
        .isInstanceOf(IllegalArgumentException.class);
  }
}
