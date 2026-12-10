/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WaitResultTest {

  @Test
  void event_nullKey_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> WaitResult.event(null, "{}"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("eventKey");
  }

  @Test
  void event_blankKey_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> WaitResult.event("  ", "{}"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("eventKey");
  }

  @Test
  void event_shouldCarryKeyAndPayload() {
    WaitResult result = WaitResult.event("user:update", "{\"id\":42}");

    assertThat(result.type()).isEqualTo(WaitResult.Type.EVENT);
    assertThat(result.eventKey()).isEqualTo("user:update");
    assertThat(result.payload()).isEqualTo("{\"id\":42}");
  }

  @Test
  void event_nullPayload_shouldBeAllowed() {
    WaitResult result = WaitResult.event("user:update", null);

    assertThat(result.type()).isEqualTo(WaitResult.Type.EVENT);
    assertThat(result.payload()).isNull();
  }

  @Test
  void sleep_shouldHaveNoKeyAndPayload() {
    WaitResult result = WaitResult.sleep();

    assertThat(result.type()).isEqualTo(WaitResult.Type.SLEEP);
    assertThat(result.eventKey()).isNull();
    assertThat(result.payload()).isNull();
  }

  @Test
  void toString_sleepResult_shouldRenderSleepBranch() {
    assertThat(WaitResult.sleep().toString()).isEqualTo("Sleep[]");
  }

  @Test
  void toString_eventResult_shouldRenderEventBranch() {
    WaitResult result = WaitResult.event("user:update", "{\"id\":42}");

    assertThat(result.toString()).isEqualTo("Event[key=user:update, payload={\"id\":42}]");
  }
}
