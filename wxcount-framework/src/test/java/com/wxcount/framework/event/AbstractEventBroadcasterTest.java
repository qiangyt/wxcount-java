/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event;

import com.wxcount.framework.tenant.TenantContext;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AbstractEventBroadcasterTest {

  private BroadcastChannelRouter router;
  private BroadcastMessageSerializer serializer;
  private TenantContext tenantContext;
  private TestBroadcaster broadcaster;

  @BeforeEach
  void setUp() {
    router = mock(BroadcastChannelRouter.class);
    serializer = mock(BroadcastMessageSerializer.class);
    tenantContext = mock(TenantContext.class);
    broadcaster = new TestBroadcaster(router, serializer, tenantContext, "inst-1", true);
  }

  @Test
  @DisplayName(
      "publish: route tenant channel + build BroadcastEvent (tenantCode + sourceInstanceId + payloadJson)")
  void publish_tenant_routing_and_event() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("guolian");
    when(router.tenantChannel("config.reload")).thenReturn("t:guolian:events:config.reload");
    when(serializer.serializePayload("payload")).thenReturn("{\"k\":\"v\"}");
    when(serializer.serialize(any())).thenReturn("json");

    broadcaster.publish("config.reload", "payload");

    ArgumentCaptor<BroadcastEvent> captor = ArgumentCaptor.forClass(BroadcastEvent.class);
    verify(serializer).serialize(captor.capture());
    BroadcastEvent event = captor.getValue();
    assertThat(event.topic()).isEqualTo("config.reload");
    assertThat(event.payloadJson()).isEqualTo("{\"k\":\"v\"}");
    assertThat(event.tenantCode()).isEqualTo("guolian");
    assertThat(event.sourceInstanceId()).isEqualTo("inst-1");
    assertThat(broadcaster.sentChannel).isEqualTo("t:guolian:events:config.reload");
    assertThat(broadcaster.sentJson).isEqualTo("json");
  }

  @Test
  @DisplayName("publishGlobal: route global channel + tenantCode=null")
  void publish_global_routing() {
    when(router.globalChannel("config.global")).thenReturn("events:config.global");
    when(serializer.serializePayload("p")).thenReturn("{}");
    when(serializer.serialize(any())).thenReturn("json");

    broadcaster.publishGlobal("config.global", "p");

    ArgumentCaptor<BroadcastEvent> captor = ArgumentCaptor.forClass(BroadcastEvent.class);
    verify(serializer).serialize(captor.capture());
    assertThat(captor.getValue().tenantCode()).isNull();
    assertThat(broadcaster.sentChannel).isEqualTo("events:config.global");
  }

  @Test
  @DisplayName("publish: null payload -> payloadJson=null")
  void publish_null_payload() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("guolian");
    when(router.tenantChannel("notify")).thenReturn("t:guolian:events:notify");
    when(serializer.serializePayload(null)).thenReturn(null);
    when(serializer.serialize(any())).thenReturn("json");

    broadcaster.publish("notify", null);

    ArgumentCaptor<BroadcastEvent> captor = ArgumentCaptor.forClass(BroadcastEvent.class);
    verify(serializer).serialize(captor.capture());
    assertThat(captor.getValue().payloadJson()).isNull();
  }

  @Test
  @DisplayName("subscribe: route tenant channel + register RawMessageHandler")
  void subscribe_tenant_routing() {
    when(router.tenantChannel("topic")).thenReturn("t:guolian:events:topic");

    broadcaster.subscribe("topic", event -> {});

    assertThat(broadcaster.capturedChannel).isEqualTo("t:guolian:events:topic");
    assertThat(broadcaster.capturedHandler).isNotNull();
  }

  @Test
  @DisplayName(
      "source filter: excludeSelf=true + own message -> listener not called back + TenantContext not set")
  void source_filter_excludes_own() {
    when(serializer.deserialize("json"))
        .thenReturn(new BroadcastEvent("t", "{}", "guolian", "inst-1", 0L));
    List<BroadcastEvent> received = new ArrayList<>();
    broadcaster.subscribe("t", received::add);

    broadcaster.capturedHandler.handle("json");

    assertThat(received).isEmpty();
    verifyNoInteractions(tenantContext);
  }

  @Test
  @DisplayName("tenant-level broadcast: setCurrentTenantCode before listener + clear after")
  void tenant_level_restores_context() {
    when(serializer.deserialize("json"))
        .thenReturn(new BroadcastEvent("t", "{}", "guolian", "inst-other", 0L));
    List<BroadcastEvent> received = new ArrayList<>();
    broadcaster.subscribe("t", received::add);

    broadcaster.capturedHandler.handle("json");

    assertThat(received).hasSize(1);
    verify(tenantContext).setCurrentTenantCode("guolian");
    verify(tenantContext).clear();
  }

  @Test
  @DisplayName("global broadcast: tenantCode=null -> TenantContext not set + listener called back")
  void global_broadcast_no_tenant_context() {
    when(serializer.deserialize("json"))
        .thenReturn(new BroadcastEvent("t", "{}", null, "inst-other", 0L));
    List<BroadcastEvent> received = new ArrayList<>();
    broadcaster.subscribe("t", received::add);

    broadcaster.capturedHandler.handle("json");

    assertThat(received).hasSize(1);
    verify(tenantContext, never()).setCurrentTenantCode(any());
    verify(tenantContext, never()).clear();
  }

  static class TestBroadcaster extends AbstractEventBroadcaster {
    String sentChannel;
    String sentJson;
    String capturedChannel;
    RawMessageHandler capturedHandler;

    TestBroadcaster(
        BroadcastChannelRouter router,
        BroadcastMessageSerializer serializer,
        TenantContext tenantContext,
        String sourceInstanceId,
        boolean excludeSelf) {
      super(router, serializer, tenantContext, sourceInstanceId, excludeSelf);
    }

    @Override
    protected void send(String channel, String json) {
      this.sentChannel = channel;
      this.sentJson = json;
    }

    @Override
    protected void subscribeChannel(String channel, RawMessageHandler handler) {
      this.capturedChannel = channel;
      this.capturedHandler = handler;
    }
  }
}
