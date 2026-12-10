/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event;

import com.wxcount.framework.tenant.TenantContext;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisPubSubEventBroadcasterTest {

  private StringRedisTemplate stringRedisTemplate;
  private RedisMessageListenerContainer container;
  private BroadcastChannelRouter router;
  private BroadcastMessageSerializer serializer;
  private TenantContext tenantContext;
  private RedisPubSubEventBroadcaster broadcaster;

  @BeforeEach
  void setUp() {
    stringRedisTemplate = mock(StringRedisTemplate.class);
    container = mock(RedisMessageListenerContainer.class);
    router = mock(BroadcastChannelRouter.class);
    serializer = mock(BroadcastMessageSerializer.class);
    tenantContext = mock(TenantContext.class);
    broadcaster =
        new RedisPubSubEventBroadcaster(
            stringRedisTemplate, container, router, serializer, tenantContext, "inst-1", true);
  }

  @Test
  @DisplayName(
      "publish: tenant-level -> convertAndSend(t:<code>:events:<topic>, json) + BroadcastEvent fields")
  void publish_tenant_level() {
    Object payload = new Object();
    when(tenantContext.getCurrentTenantCode()).thenReturn("guolian");
    when(router.tenantChannel("config.reload")).thenReturn("t:guolian:events:config.reload");
    when(serializer.serializePayload(payload)).thenReturn("{\"k\":\"v\"}");
    when(serializer.serialize(any())).thenReturn("json");

    broadcaster.publish("config.reload", payload);

    ArgumentCaptor<BroadcastEvent> captor = ArgumentCaptor.forClass(BroadcastEvent.class);
    verify(serializer).serialize(captor.capture());
    BroadcastEvent event = captor.getValue();
    assertThat(event.topic()).isEqualTo("config.reload");
    assertThat(event.payloadJson()).isEqualTo("{\"k\":\"v\"}");
    assertThat(event.tenantCode()).isEqualTo("guolian");
    assertThat(event.sourceInstanceId()).isEqualTo("inst-1");

    verify(stringRedisTemplate).convertAndSend("t:guolian:events:config.reload", "json");
  }

  @Test
  @DisplayName("publishGlobal: -> convertAndSend(events:<topic>, json) + tenantCode=null")
  void publish_global() {
    Object payload = new Object();
    when(router.globalChannel("config.global")).thenReturn("events:config.global");
    when(serializer.serializePayload(payload)).thenReturn("{}");
    when(serializer.serialize(any())).thenReturn("json");

    broadcaster.publishGlobal("config.global", payload);

    ArgumentCaptor<BroadcastEvent> captor = ArgumentCaptor.forClass(BroadcastEvent.class);
    verify(serializer).serialize(captor.capture());
    assertThat(captor.getValue().tenantCode()).isNull();
    verify(stringRedisTemplate).convertAndSend("events:config.global", "json");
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
  @DisplayName(
      "subscribe: tenant-level -> addMessageListener(ChannelTopic(t:<code>:events:<topic>))")
  void subscribe_tenant_level_registers_listener() {
    when(router.tenantChannel("config.reload")).thenReturn("t:guolian:events:config.reload");

    broadcaster.subscribe("config.reload", event -> {});

    verify(container)
        .addMessageListener(
            any(MessageListener.class), eq(new ChannelTopic("t:guolian:events:config.reload")));
  }

  @Test
  @DisplayName("subscribeGlobal: -> addMessageListener(ChannelTopic(events:<topic>))")
  void subscribe_global_registers_listener() {
    when(router.globalChannel("config.global")).thenReturn("events:config.global");

    broadcaster.subscribeGlobal("config.global", event -> {});

    verify(container)
        .addMessageListener(
            any(MessageListener.class), eq(new ChannelTopic("events:config.global")));
  }

  @Test
  @DisplayName("source filter: excludeSelf=true + own-process message -> listener not called back")
  void exclude_self_filters_own_messages() {
    when(router.tenantChannel("t")).thenReturn("t:guolian:events:t");
    when(serializer.deserialize("json"))
        .thenReturn(new BroadcastEvent("t", "{}", "guolian", "inst-1", 0L));

    List<BroadcastEvent> received = new ArrayList<>();
    broadcaster.subscribe("t", received::add);

    captureListener().onMessage(mockMessage("json"), null);

    assertThat(received).isEmpty();
  }

  @Test
  @DisplayName("source filter: excludeSelf=true + remote message -> listener called back")
  void exclude_self_passes_remote_messages() {
    when(router.tenantChannel("t")).thenReturn("t:guolian:events:t");
    when(serializer.deserialize("json"))
        .thenReturn(new BroadcastEvent("t", "{}", "guolian", "inst-other", 0L));

    List<BroadcastEvent> received = new ArrayList<>();
    broadcaster.subscribe("t", received::add);

    captureListener().onMessage(mockMessage("json"), null);

    assertThat(received).hasSize(1);
  }

  @Test
  @DisplayName("source filter: excludeSelf=false + own-process message -> listener called back")
  void no_exclude_self_receives_own_messages() {
    RedisPubSubEventBroadcaster noExcludeBroadcaster =
        new RedisPubSubEventBroadcaster(
            stringRedisTemplate, container, router, serializer, tenantContext, "inst-1", false);
    when(router.tenantChannel("t")).thenReturn("t:guolian:events:t");
    when(serializer.deserialize("json"))
        .thenReturn(new BroadcastEvent("t", "{}", "guolian", "inst-1", 0L));

    List<BroadcastEvent> received = new ArrayList<>();
    noExcludeBroadcaster.subscribe("t", received::add);

    captureListener().onMessage(mockMessage("json"), null);

    assertThat(received).hasSize(1);
  }

  private MessageListener captureListener() {
    ArgumentCaptor<MessageListener> captor = ArgumentCaptor.forClass(MessageListener.class);
    verify(container).addMessageListener(captor.capture(), any(ChannelTopic.class));
    return captor.getValue();
  }

  private Message mockMessage(String body) {
    Message message = mock(Message.class);
    when(message.getBody()).thenReturn(body.getBytes(StandardCharsets.UTF_8));
    return message;
  }
}
