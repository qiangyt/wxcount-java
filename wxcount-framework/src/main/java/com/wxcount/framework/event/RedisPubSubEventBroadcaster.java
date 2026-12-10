/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event;

import com.wxcount.framework.tenant.TenantContext;
import java.nio.charset.StandardCharsets;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

public class RedisPubSubEventBroadcaster extends AbstractEventBroadcaster {

  private final StringRedisTemplate stringRedisTemplate;
  private final RedisMessageListenerContainer container;

  public RedisPubSubEventBroadcaster(
      StringRedisTemplate stringRedisTemplate,
      RedisMessageListenerContainer container,
      BroadcastChannelRouter router,
      BroadcastMessageSerializer serializer,
      TenantContext tenantContext,
      String sourceInstanceId,
      boolean excludeSelf) {
    super(router, serializer, tenantContext, sourceInstanceId, excludeSelf);
    this.stringRedisTemplate = stringRedisTemplate;
    this.container = container;
  }

  @Override
  protected void send(String channel, String json) {
    stringRedisTemplate.convertAndSend(channel, json);
  }

  @Override
  protected void subscribeChannel(String channel, RawMessageHandler handler) {

    MessageListener redisListener =
        (Message message, byte[] pattern) ->
            handler.handle(new String(message.getBody(), StandardCharsets.UTF_8));
    container.addMessageListener(redisListener, new ChannelTopic(channel));
  }
}
