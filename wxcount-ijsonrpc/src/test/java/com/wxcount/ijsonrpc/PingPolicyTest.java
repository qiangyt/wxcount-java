/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PingPolicyTest {

  @Test
  void nonPositiveValuesAreRejected() {
    assertThatThrownBy(() -> new PingPolicy(0, 30_000))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PingPolicy(10_000, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PingPolicy(-1, -1)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void defaultPolicyIsTenSecondsPingThirtySecondsWindow() {
    assertThat(PingPolicy.DEFAULT.pingIntervalMs()).isEqualTo(10_000);
    assertThat(PingPolicy.DEFAULT.pongTimeoutMs()).isEqualTo(30_000);
  }
}
