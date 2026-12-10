/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.document.embedding;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;

@DisplayName("RateGate.GuavaRateGate")
class GuavaRateGateTest {

  @Test
  @DisplayName("acquire：正常 token 数（高速率桶不阻塞）正常返回")
  void acquire_normalTokens_completes() {

    RateGate.GuavaRateGate gate = new RateGate.GuavaRateGate(1_000_000, 1_000_000);

    assertThatCode(() -> gate.acquire(100)).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("acquire：estimatedTokens=0 按 1 计（Math.max(token,1)），正常返回")
  void acquire_zeroTokens_treatedAsOne() {
    RateGate.GuavaRateGate gate = new RateGate.GuavaRateGate(1_000_000, 1_000_000);

    assertThatCode(() -> gate.acquire(0)).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("acquire：estimatedTokens 为负 按 1 计，正常返回")
  void acquire_negativeTokens_treatedAsOne() {
    RateGate.GuavaRateGate gate = new RateGate.GuavaRateGate(1_000_000, 1_000_000);

    assertThatCode(() -> gate.acquire(-5)).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("连续多次 acquire（RPM 桶每批 1 permit）在高速率下均正常返回")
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
