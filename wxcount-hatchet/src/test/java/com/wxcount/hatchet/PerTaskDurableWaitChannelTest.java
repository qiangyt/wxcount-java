/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.DurableWaitChannel;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.WaitCondition;
import com.wxcount.hatchet.sdk.WaitResult;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PerTaskDurableWaitChannelTest {

  @Test
  void waitFor_nonV1Channel_shouldDelegateDirectly() {
    AtomicReference<List<WaitCondition>> captured = new AtomicReference<>();
    DurableWaitChannel fakeChannel =
        conditions -> {
          captured.set(conditions);
          return WaitResult.event("evt", "payload");
        };

    PerTaskDurableWaitChannel facade = new PerTaskDurableWaitChannel(fakeChannel, "task-xyz", 1);
    List<WaitCondition> conditions = List.of(WaitCondition.event("evt"));
    WaitResult result = facade.waitFor(conditions);

    assertThat(result.type()).isEqualTo(WaitResult.Type.EVENT);
    assertThat(result.eventKey()).isEqualTo("evt");
    assertThat(result.payload()).isEqualTo("payload");
    assertThat(captured.get()).isEqualTo(conditions);
  }

  @Test
  void constructor_nullDelegate_shouldThrow() {
    assertThatThrownBy(() -> new PerTaskDurableWaitChannel(null, "task-1", 1))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("delegate");
  }

  @Test
  void constructor_nullTaskId_shouldThrow() {
    assertThatThrownBy(() -> new PerTaskDurableWaitChannel(new FakeChannel(), null, 1))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("taskRunExternalId");
  }

  @Test
  void constructor_blankTaskId_shouldThrow() {
    assertThatThrownBy(() -> new PerTaskDurableWaitChannel(new FakeChannel(), "  ", 1))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("taskRunExternalId");
  }

  @Test
  void constructor_zeroInvocationCount_shouldThrow() {
    assertThatThrownBy(() -> new PerTaskDurableWaitChannel(new FakeChannel(), "task-1", 0))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("invocationCount");
  }

  @Test
  void constructor_negativeInvocationCount_shouldThrow() {
    assertThatThrownBy(() -> new PerTaskDurableWaitChannel(new FakeChannel(), "task-1", -1))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("invocationCount");
  }

  static class FakeChannel implements DurableWaitChannel {
    @Override
    public WaitResult waitFor(List<WaitCondition> conditions) {
      return WaitResult.sleep();
    }
  }
}
