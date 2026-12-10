/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import com.wxcount.framework.event.hub.transport.TransportBindings;
import com.wxcount.framework.event.hub.transport.TransportPublisher;
import com.wxcount.framework.event.hub.transport.TransportSubscriber;
import com.wxcount.framework.tenant.TenantContext;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@AutoConfiguration
@ConditionalOnClass({ApplicationEventPublisher.class})
@ConditionalOnProperty(
    prefix = "wxcount.event.hub",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
@EnableConfigurationProperties(EventHubProperties.class)
public class EventHubAutoConfiguration {

  @Bean
  public SubscriberRegistry subscriberRegistry(ApplicationContext applicationContext) {
    SubscriberRegistry registry = new SubscriberRegistry();
    registry.setApplicationContext(applicationContext);
    return registry;
  }

  @Bean
  public SoleSelector soleSelector() {
    return new SoleSelector();
  }

  @Bean
  public RoundRobinSelector roundRobinSelector() {
    return new RoundRobinSelector();
  }

  @Bean
  public PrioritySelector prioritySelector() {
    return new PrioritySelector();
  }

  @Bean
  @Primary
  public CompositeUnicastSelector compositeUnicastSelector(
      SoleSelector soleSelector,
      RoundRobinSelector roundRobinSelector,
      PrioritySelector prioritySelector) {
    return new CompositeUnicastSelector(soleSelector, roundRobinSelector, prioritySelector);
  }

  @Bean
  public Executor eventHubTaskExecutor(EventHubProperties properties) {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(properties.getAsyncCorePoolSize());
    executor.setMaxPoolSize(properties.getAsyncMaxPoolSize());
    executor.setQueueCapacity(properties.getAsyncQueueCapacity());
    executor.setThreadNamePrefix("eventhub-async-");
    executor.initialize();
    return executor;
  }

  @Bean
  public TransportBindings transportBindings(
      ObjectProvider<TransportPublisher> publisherProvider,
      ObjectProvider<TransportSubscriber> subscriberProvider) {
    return new TransportBindings(
        publisherProvider.getIfAvailable(), subscriberProvider.getIfAvailable());
  }

  @Bean
  public DispatchEngine dispatchEngine(
      ApplicationEventPublisher springPublisher,
      SubscriberRegistry subscriberRegistry,
      CompositeUnicastSelector unicastSelector,
      EventHubProperties properties,
      ObjectProvider<MeterRegistry> meterRegistryProvider,
      Executor eventHubTaskExecutor,
      TransportBindings transportBindings,
      ObjectProvider<TenantContext> tenantContextProvider) {
    MeterRegistry meterRegistry = meterRegistryProvider.getIfAvailable(SimpleMeterRegistry::new);
    return new DefaultDispatchEngine(
        springPublisher,
        subscriberRegistry,
        unicastSelector,
        properties.getMaxChainDepth(),
        meterRegistry,
        eventHubTaskExecutor,
        transportBindings,
        tenantContextProvider.getIfAvailable());
  }

  @Bean
  public EventHub eventHub(DispatchEngine dispatchEngine) {
    return new DefaultEventHub(dispatchEngine);
  }
}
