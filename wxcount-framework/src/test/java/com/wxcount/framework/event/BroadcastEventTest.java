package com.wxcount.framework.event;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BroadcastEventTest {

  @Test
  @DisplayName("BroadcastEvent：字段完整 + 显式构造")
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
  @DisplayName("BroadcastEvent：全局广播 tenantCode 为 null")
  void global_event_tenant_code_null() {
    BroadcastEvent event =
        new BroadcastEvent("config.reload.global", "{}", null, "inst-uuid-1", 1751000000L);

    assertThat(event.tenantCode()).isNull();
  }

  @Test
  @DisplayName("BroadcastEventListener：onEvent 收到 event（函数式接口）")
  void listener_receives_event() {
    BroadcastEvent event =
        new BroadcastEvent("sample.echo", "\"hi\"", null, "inst-uuid-1", 1751000000L);
    List<BroadcastEvent> received = new ArrayList<>();
    BroadcastEventListener listener = received::add;

    listener.onEvent(event);

    assertThat(received).containsExactly(event);
  }
}
