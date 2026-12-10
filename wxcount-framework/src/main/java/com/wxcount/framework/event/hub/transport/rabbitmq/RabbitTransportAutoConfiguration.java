/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub.transport.rabbitmq;

import com.wxcount.framework.event.hub.transport.TransportPublisher;
import com.wxcount.framework.event.hub.transport.TransportSubscriber;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnClass(RabbitTemplate.class)
@ConditionalOnProperty(prefix = "wxcount.event.transport.rabbitmq", name = "uri")
@EnableConfigurationProperties(RabbitTransportProperties.class)
public class RabbitTransportAutoConfiguration {

  @Bean
  public CachingConnectionFactory eventTransportConnectionFactory(
      RabbitTransportProperties properties) {
    CachingConnectionFactory factory = new CachingConnectionFactory();
    factory.setUri(properties.getUri());
    if (properties.getVhost() != null) {
      factory.setVirtualHost(properties.getVhost());
    }
    return factory;
  }

  @Bean
  public RabbitTemplate eventTransportRabbitTemplate(
      CachingConnectionFactory eventTransportConnectionFactory) {
    return new RabbitTemplate(eventTransportConnectionFactory);
  }

  @Bean
  public RabbitAdmin eventTransportAmqpAdmin(
      CachingConnectionFactory eventTransportConnectionFactory) {
    return new RabbitAdmin(eventTransportConnectionFactory);
  }

  @Bean
  public TopicExchange eventTransportExchange(RabbitTransportProperties properties) {
    return RabbitTransportSubscriber.newTopicExchange(properties.getExchange());
  }

  @Bean
  public DirectExchange eventTransportDeadLetterExchange(RabbitTransportProperties properties) {
    return RabbitTransportSubscriber.newDeadLetterExchange(
        RabbitTransportSubscriber.deadLetterExchangeName(properties.getExchange()));
  }

  @Bean
  @ConditionalOnProperty(prefix = "wxcount.event.transport.rabbitmq", name = "app-queue")
  public Queue eventTransportAppQueue(RabbitTransportProperties properties) {
    return RabbitTransportSubscriber.newMainQueue(
        properties.getAppQueue(),
        RabbitTransportSubscriber.deadLetterExchangeName(properties.getExchange()));
  }

  @Bean
  @ConditionalOnProperty(prefix = "wxcount.event.transport.rabbitmq", name = "app-queue")
  public Binding eventTransportAppQueueBinding(
      RabbitTransportProperties properties, Queue eventTransportAppQueue) {
    return RabbitTransportSubscriber.newEventBinding(
        eventTransportAppQueue, properties.getExchange());
  }

  @Bean
  @ConditionalOnProperty(prefix = "wxcount.event.transport.rabbitmq", name = "app-queue")
  public Queue eventTransportAppQueueDeadLetter(RabbitTransportProperties properties) {
    return RabbitTransportSubscriber.newDeadLetterQueue(properties.getAppQueue());
  }

  @Bean
  @ConditionalOnProperty(prefix = "wxcount.event.transport.rabbitmq", name = "app-queue")
  public Binding eventTransportAppQueueDeadLetterBinding(
      RabbitTransportProperties properties, Queue eventTransportAppQueueDeadLetter) {
    return RabbitTransportSubscriber.newDeadLetterBinding(
        eventTransportAppQueueDeadLetter,
        RabbitTransportSubscriber.deadLetterExchangeName(properties.getExchange()));
  }

  @Bean
  public TransportPublisher rabbitTransportPublisher(
      RabbitTemplate eventTransportRabbitTemplate, RabbitTransportProperties properties) {
    return new RabbitTransportPublisher(eventTransportRabbitTemplate, properties);
  }

  @Bean
  public TransportSubscriber rabbitTransportSubscriber(
      CachingConnectionFactory eventTransportConnectionFactory,
      RabbitAdmin eventTransportAmqpAdmin,
      RabbitTransportProperties properties) {
    return new RabbitTransportSubscriber(
        eventTransportConnectionFactory, eventTransportAmqpAdmin, properties);
  }
}
