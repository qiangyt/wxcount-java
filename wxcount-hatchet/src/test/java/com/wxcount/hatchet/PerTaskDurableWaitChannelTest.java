/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.v1.dispatcher.V1DispatcherGrpc;
import com.wxcount.hatchet.sdk.DurableWaitChannel;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRunEvictedException;
import com.wxcount.hatchet.sdk.WaitCondition;
import com.wxcount.hatchet.sdk.WaitResult;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class PerTaskDurableWaitChannelTest {

  private static final Runnable NO_MARK = () -> {};

  @Test
  void waitFor_nonV1Channel_shouldDelegateDirectly() {
    AtomicReference<List<WaitCondition>> captured = new AtomicReference<>();
    DurableWaitChannel fakeChannel =
        conditions -> {
          captured.set(conditions);
          return WaitResult.event("evt", "payload");
        };

    PerTaskDurableWaitChannel facade =
        new PerTaskDurableWaitChannel(fakeChannel, "task-xyz", 1, NO_MARK);
    List<WaitCondition> conditions = List.of(WaitCondition.event("evt"));
    WaitResult result = facade.waitFor(conditions);

    assertThat(result.type()).isEqualTo(WaitResult.Type.EVENT);
    assertThat(result.eventKey()).isEqualTo("evt");
    assertThat(result.payload()).isEqualTo("payload");
    assertThat(captured.get()).isEqualTo(conditions);
  }

  @Test
  void waitFor_v1ChannelThrowsEvicted_marksRunThenRethrows() {
    List<String> order = new ArrayList<>();
    HatchetRunEvictedException evicted =
        new HatchetRunEvictedException("v1 server evict: taskId=task-1 reason=stale invocation");
    FakeV1Channel v1 = new FakeV1Channel(evicted);
    PerTaskDurableWaitChannel facade =
        new PerTaskDurableWaitChannel(v1, "task-1", 2, () -> order.add("mark"));

    assertThatThrownBy(
            () -> {
              try {
                facade.waitFor(List.of(WaitCondition.event("evt")));
              } catch (HatchetRunEvictedException e) {
                order.add("handler caught");
                throw e;
              }
            })
        .isSameAs(evicted);

    assertThat(v1.waits).containsExactly("task-1:2");
    assertThat(order)
        .as("the mark must be set before the eviction exception reaches the handler")
        .containsExactly("mark", "handler caught");
  }

  @Test
  void waitFor_v1ChannelThrowsOtherException_doesNotMarkRun() {
    List<String> marks = new ArrayList<>();
    IllegalStateException boom = new IllegalStateException("engine boom");
    PerTaskDurableWaitChannel facade =
        new PerTaskDurableWaitChannel(
            new FakeV1Channel(boom), "task-1", 1, () -> marks.add("mark"));

    assertThatThrownBy(() -> facade.waitFor(List.of(WaitCondition.event("evt")))).isSameAs(boom);
    assertThat(marks).isEmpty();
  }

  @Test
  void constructor_nullDelegate_shouldThrow() {
    assertThatThrownBy(() -> new PerTaskDurableWaitChannel(null, "task-1", 1, NO_MARK))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("delegate");
  }

  @Test
  void constructor_nullTaskId_shouldThrow() {
    assertThatThrownBy(() -> new PerTaskDurableWaitChannel(new FakeChannel(), null, 1, NO_MARK))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("taskRunExternalId");
  }

  @Test
  void constructor_blankTaskId_shouldThrow() {
    assertThatThrownBy(() -> new PerTaskDurableWaitChannel(new FakeChannel(), "  ", 1, NO_MARK))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("taskRunExternalId");
  }

  @Test
  void constructor_zeroInvocationCount_shouldThrow() {
    assertThatThrownBy(() -> new PerTaskDurableWaitChannel(new FakeChannel(), "task-1", 0, NO_MARK))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("invocationCount");
  }

  @Test
  void constructor_negativeInvocationCount_shouldThrow() {
    assertThatThrownBy(
            () -> new PerTaskDurableWaitChannel(new FakeChannel(), "task-1", -1, NO_MARK))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("invocationCount");
  }

  @Test
  void constructor_nullOnEvicted_shouldThrow() {
    assertThatThrownBy(() -> new PerTaskDurableWaitChannel(new FakeChannel(), "task-1", 1, null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("onEvicted");
  }

  static class FakeChannel implements DurableWaitChannel {
    @Override
    public WaitResult waitFor(List<WaitCondition> conditions) {
      return WaitResult.sleep();
    }
  }

  static final class FakeV1Channel extends V1DurableWaitChannel {
    private final RuntimeException toThrow;
    private final List<String> waits = new ArrayList<>();

    FakeV1Channel(RuntimeException toThrow) {
      super(mock(V1DispatcherGrpc.V1DispatcherStub.class), "worker-fake", null);
      this.toThrow = toThrow;
    }

    @Override
    public WaitResult waitFor(
        String durableTaskExternalId, int invocationCount, List<WaitCondition> conditions) {
      waits.add(durableTaskExternalId + ":" + invocationCount);
      if (toThrow != null) {
        throw toThrow;
      }
      return WaitResult.sleep();
    }
  }
}
