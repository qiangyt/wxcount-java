/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event;

import com.wxcount.common.json.Jackson;
import com.wxcount.framework.tenant.TenantContext;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import tools.jackson.databind.ObjectMapper;

@AutoConfiguration(
    afterName = "org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration")
@ConditionalOnClass({StringRedisTemplate.class, TenantContext.class})
@ConditionalOnProperty(
    prefix = "wxcount.event.broadcast",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
@EnableConfigurationProperties(EventBroadcastProperties.class)
public class EventBroadcastAutoConfiguration {

  @Bean
  @ConditionalOnMissingBean
  public BroadcastMessageSerializer broadcastMessageSerializer(Jackson jackson) {
    return new JsonBroadcastMessageSerializer(jackson);
  }

  @Bean
  @ConditionalOnMissingBean
  public BroadcastChannelRouter broadcastChannelRouter(
      TenantContext tenantContext,
      @Value("${wxcount.broadcast.global-channel-prefix:}") String globalChannelPrefix) {
    return new BroadcastChannelRouter(tenantContext, globalChannelPrefix);
  }

  @Bean
  @ConditionalOnMissingBean
  public RedisMessageListenerContainer eventBroadcastRedisMessageListenerContainer(
      RedisConnectionFactory connectionFactory) {
    RedisMessageListenerContainer container = new RedisMessageListenerContainer();
    container.setConnectionFactory(connectionFactory);
    return container;
  }

  @Bean
  @ConditionalOnMissingBean
  public EventBroadcaster eventBroadcaster(
      StringRedisTemplate stringRedisTemplate,
      RedisMessageListenerContainer eventBroadcastRedisMessageListenerContainer,
      BroadcastChannelRouter broadcastChannelRouter,
      BroadcastMessageSerializer broadcastMessageSerializer,
      TenantContext tenantContext,
      EventBroadcastProperties properties) {
    String sourceInstanceId = UUID.randomUUID().toString();
    return new RedisPubSubEventBroadcaster(
        stringRedisTemplate,
        eventBroadcastRedisMessageListenerContainer,
        broadcastChannelRouter,
        broadcastMessageSerializer,
        tenantContext,
        sourceInstanceId,
        properties.isExcludeSelf());
  }
}
