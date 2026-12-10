/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.embedding;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;

@DisplayName("RateGate.GuavaRateGate")
class GuavaRateGateTest {

  @Test
  @DisplayName("acquire: normal token count (high-rate bucket does not block) returns normally")
  void acquire_normalTokens_completes() {

    RateGate.GuavaRateGate gate = new RateGate.GuavaRateGate(1_000_000, 1_000_000);

    assertThatCode(() -> gate.acquire(100)).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("acquire: estimatedTokens=0 counts as 1 (Math.max(token,1)), returns normally")
  void acquire_zeroTokens_treatedAsOne() {
    RateGate.GuavaRateGate gate = new RateGate.GuavaRateGate(1_000_000, 1_000_000);

    assertThatCode(() -> gate.acquire(0)).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("acquire: negative estimatedTokens counts as 1, returns normally")
  void acquire_negativeTokens_treatedAsOne() {
    RateGate.GuavaRateGate gate = new RateGate.GuavaRateGate(1_000_000, 1_000_000);

    assertThatCode(() -> gate.acquire(-5)).doesNotThrowAnyException();
  }

  @Test
  @DisplayName(
      "multiple acquire calls in a row (RPM bucket grants 1 permit per batch) all return at high rate")
  void acquire_multipleBatches_complete() {
    RateGate.GuavaRateGate gate = new RateGate.GuavaRateGate(1_000_000, 1_000_000);

    assertThatCode(
            () -> {
              for (int i = 0; i < 5; i++) {
                gate.acquire(10);
              }
            })
        .doesNotThrowAnyException();
  }
}
