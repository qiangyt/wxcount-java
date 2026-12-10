/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BroadcastEventTest {

  @Test
  @DisplayName("BroadcastEvent: fields complete + explicit construction")
  void fields_populated() {
    BroadcastEvent event =
        new BroadcastEvent("config.reload", "{\"k\":\"v\"}", "guolian", "inst-uuid-1", 1751000000L);

    assertThat(event.topic()).isEqualTo("config.reload");
    assertThat(event.payloadJson()).isEqualTo("{\"k\":\"v\"}");
    assertThat(event.tenantCode()).isEqualTo("guolian");
    assertThat(event.sourceInstanceId()).isEqualTo("inst-uuid-1");
    assertThat(event.timestamp()).isEqualTo(1751000000L);
  }

  @Test
  @DisplayName("BroadcastEvent: global broadcast tenantCode is null")
  void global_event_tenant_code_null() {
    BroadcastEvent event =
        new BroadcastEvent("config.reload.global", "{}", null, "inst-uuid-1", 1751000000L);

    assertThat(event.tenantCode()).isNull();
  }

  @Test
  @DisplayName("BroadcastEventListener: onEvent receives event (functional interface)")
  void listener_receives_event() {
    BroadcastEvent event =
        new BroadcastEvent("sample.echo", "\"hi\"", null, "inst-uuid-1", 1751000000L);
    List<BroadcastEvent> received = new ArrayList<>();
    BroadcastEventListener listener = received::add;

    listener.onEvent(event);

    assertThat(received).containsExactly(event);
  }
}
