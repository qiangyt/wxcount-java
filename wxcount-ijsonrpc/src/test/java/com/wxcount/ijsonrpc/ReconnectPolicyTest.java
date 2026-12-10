/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReconnectPolicyTest {

  @Test
  void exponentialBackoffWithCap() {
    ReconnectPolicy policy = new ReconnectPolicy(1000, 5000);
    assertThat(policy.backoffFor(1)).isEqualTo(1000);
    assertThat(policy.backoffFor(2)).isEqualTo(2000);
    assertThat(policy.backoffFor(3)).isEqualTo(4000);
    assertThat(policy.backoffFor(4)).isEqualTo(5000);
    assertThat(policy.backoffFor(10)).isEqualTo(5000);
  }

  @Test
  void firstAttemptIsInitial() {
    ReconnectPolicy policy = new ReconnectPolicy(500, 10000);
    assertThat(policy.backoffFor(0)).isEqualTo(500);
  }

  @Test
  void hugeValuesCapWithoutOverflow() {

    ReconnectPolicy policy = new ReconnectPolicy(Long.MAX_VALUE / 2, Long.MAX_VALUE);
    assertThat(policy.backoffFor(3)).isEqualTo(Long.MAX_VALUE);
    assertThat(policy.backoffFor(10)).isPositive();
  }

  @Test
  void nonPositiveInitialBackoffIsRejected() {

    assertThatThrownBy(() -> new ReconnectPolicy(0, 5000))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("initialBackoffMs");
    assertThatThrownBy(() -> new ReconnectPolicy(-1, 5000)).isInstanceOf(BadRequestException.class);
  }

  @Test
  void maxBackoffBelowInitialIsRejected() {

    assertThatThrownBy(() -> new ReconnectPolicy(3000, 1000))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("maxBackoffMs");
  }

  @Test
  void defaultPolicyPassesValidation() {

    assertThat(ReconnectPolicy.DEFAULT.initialBackoffMs()).isPositive();
    assertThat(ReconnectPolicy.DEFAULT.maxBackoffMs())
        .isGreaterThanOrEqualTo(ReconnectPolicy.DEFAULT.initialBackoffMs());
  }
}
