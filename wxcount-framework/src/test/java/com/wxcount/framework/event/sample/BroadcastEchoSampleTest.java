/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.sample;

import com.wxcount.framework.event.BroadcastEvent;
import com.wxcount.framework.event.BroadcastEventListener;
import com.wxcount.framework.event.EventBroadcaster;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class BroadcastEchoSampleTest {

  private EventBroadcaster eventBroadcaster;
  private BroadcastEchoSample sample;

  @BeforeEach
  void setUp() {
    eventBroadcaster = mock(EventBroadcaster.class);
    sample = new BroadcastEchoSample(eventBroadcaster);
  }

  @Test
  @DisplayName("subscribe(global=true) -> subscribeGlobal")
  void subscribe_global_delegates() {
    sample.subscribe("sample.echo", true);

    verify(eventBroadcaster).subscribeGlobal(eq("sample.echo"), org.mockito.ArgumentMatchers.any());
  }

  @Test
  @DisplayName("subscribe(global=false) -> subscribe")
  void subscribe_tenant_delegates() {
    sample.subscribe("sample.echo", false);

    verify(eventBroadcaster).subscribe(eq("sample.echo"), org.mockito.ArgumentMatchers.any());
  }

  @Test
  @DisplayName("trigger(global=true) -> publishGlobal")
  void trigger_global_delegates() {
    sample.trigger("sample.echo", "hi", true);

    verify(eventBroadcaster).publishGlobal("sample.echo", "hi");
  }

  @Test
  @DisplayName("trigger(global=false) -> publish")
  void trigger_tenant_delegates() {
    sample.trigger("sample.echo", "hi", false);

    verify(eventBroadcaster).publish("sample.echo", "hi");
  }

  @Test
  @DisplayName("listener receives event -> recorded into received")
  void listener_records_received() {
    sample.subscribe("sample.echo", true);

    BroadcastEventListener listener = captureListener();
    BroadcastEvent event = new BroadcastEvent("sample.echo", "\"hi\"", null, "inst-1", 1751000000L);

    listener.onEvent(event);

    assertThat(sample.getReceived()).containsExactly(event);
  }

  @Test
  @DisplayName(
      "getReceived -> snapshot copy (clearReceived does not affect already-taken snapshot)")
  void get_received_returns_snapshot() {
    sample.subscribe("t", true);
    BroadcastEventListener listener = captureListener();
    BroadcastEvent event = new BroadcastEvent("t", "{}", null, "inst", 0L);

    listener.onEvent(event);
    java.util.List<BroadcastEvent> snapshot = sample.getReceived();

    sample.clearReceived();
    assertThat(snapshot).hasSize(1);
    assertThat(sample.getReceived()).isEmpty();
  }

  private BroadcastEventListener captureListener() {
    ArgumentCaptor<BroadcastEventListener> captor =
        ArgumentCaptor.forClass(BroadcastEventListener.class);
    verify(eventBroadcaster).subscribeGlobal(any(String.class), captor.capture());
    return captor.getValue();
  }
}
