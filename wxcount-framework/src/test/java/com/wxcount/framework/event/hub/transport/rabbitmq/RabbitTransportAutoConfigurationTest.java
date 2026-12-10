/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.event.hub.transport.rabbitmq;

import com.wxcount.framework.event.hub.EventHubAutoConfiguration;
import com.wxcount.framework.event.hub.transport.TransportBindings;
import com.wxcount.framework.event.hub.transport.TransportPublisher;
import com.wxcount.framework.event.hub.transport.TransportSubscriber;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class RabbitTransportAutoConfigurationTest {

  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(RabbitTransportAutoConfiguration.class));

  @Test
  @DisplayName("配置 uri → 装配全套，发布桥/订阅桥以 SPI 接口暴露")
  void withUri_assemblesFullSet() {
    contextRunner
        .withPropertyValues(
            "wxcount.event.transport.rabbitmq.uri=amqp://guest:guest@localhost:5672/%2F")
        .run(
            context -> {
              assertThat(context).hasSingleBean(TransportPublisher.class);
              assertThat(context).hasSingleBean(TransportSubscriber.class);
              assertThat(context.getBean(TransportPublisher.class))
                  .isInstanceOf(RabbitTransportPublisher.class);
              assertThat(context.getBean(TransportSubscriber.class))
                  .isInstanceOf(RabbitTransportSubscriber.class);
              assertThat(context).hasSingleBean(CachingConnectionFactory.class);
              assertThat(context).hasSingleBean(RabbitTemplate.class);
              assertThat(context).hasSingleBean(RabbitAdmin.class);
              TopicExchange exchange = context.getBean(TopicExchange.class);
              assertThat(exchange.getName()).isEqualTo("wxcount-iam.events");
              assertThat(exchange.isDurable()).isTrue();
              DirectExchange dlx = context.getBean(DirectExchange.class);
              assertThat(dlx.getName()).isEqualTo("wxcount-iam.events.dlx");
            });
  }

  @Test
  @DisplayName("未配置 uri → 不产任何 bean（无传输缺省）")
  void withoutUri_assemblesNothing() {
    contextRunner.run(
        context -> {
          assertThat(context).doesNotHaveBean(TransportPublisher.class);
          assertThat(context).doesNotHaveBean(TransportSubscriber.class);
          assertThat(context).doesNotHaveBean(CachingConnectionFactory.class);
          assertThat(context).doesNotHaveBean(RabbitAdmin.class);
        });
  }

  @Test
  @DisplayName("显式 vhost 键覆盖 uri 内嵌 vhost")
  void explicitVhost_overridesUriEmbedded() {
    contextRunner
        .withPropertyValues(
            "wxcount.event.transport.rabbitmq.uri=amqp://guest:guest@localhost:5672/fromuri",
            "wxcount.event.transport.rabbitmq.vhost=explicit")
        .run(
            context -> {
              CachingConnectionFactory factory = context.getBean(CachingConnectionFactory.class);
              assertThat(factory.getVirtualHost()).isEqualTo("explicit");
            });
  }

  @Test
  @DisplayName("未配 vhost 键 → 用 uri 内嵌 vhost")
  void noExplicitVhost_usesUriEmbedded() {
    contextRunner
        .withPropertyValues(
            "wxcount.event.transport.rabbitmq.uri=amqp://guest:guest@localhost:5672/fromuri")
        .run(
            context -> {
              CachingConnectionFactory factory = context.getBean(CachingConnectionFactory.class);
              assertThat(factory.getVirtualHost()).isEqualTo("fromuri");
            });
  }

  @Test
  @DisplayName("app-queue 配置 → 队列（durable + 死信参数）+ evt.# 绑定 + 死信队列装配，与动态路径同参数")
  void withAppQueue_assemblesQueueTopology() {
    contextRunner
        .withPropertyValues(
            "wxcount.event.transport.rabbitmq.uri=amqp://guest:guest@localhost:5672/%2F",
            "wxcount.event.transport.rabbitmq.app-queue=iam.app")
        .run(
            context -> {
              Queue appQueue = context.getBean("eventTransportAppQueue", Queue.class);
              assertThat(appQueue.getName()).isEqualTo("iam.app");
              assertThat(appQueue.isDurable()).isTrue();
              assertThat(appQueue.getArguments())
                  .containsEntry("x-dead-letter-exchange", "wxcount-iam.events.dlx")
                  .containsEntry("x-dead-letter-routing-key", "iam.app.dlq");
              Binding binding = context.getBean("eventTransportAppQueueBinding", Binding.class);
              assertThat(binding.getRoutingKey()).isEqualTo("evt.#");
              assertThat(binding.getExchange()).isEqualTo("wxcount-iam.events");
              Queue dlq = context.getBean("eventTransportAppQueueDeadLetter", Queue.class);
              assertThat(dlq.getName()).isEqualTo("iam.app.dlq");
            });
  }

  @Test
  @DisplayName("未配 app-queue → 队列拓扑 bean 不装配（动态队列由 subscribe 声明）")
  void withoutAppQueue_noQueueTopology() {
    contextRunner
        .withPropertyValues(
            "wxcount.event.transport.rabbitmq.uri=amqp://guest:guest@localhost:5672/%2F")
        .run(
            context -> {
              assertThat(context).doesNotHaveBean("eventTransportAppQueue");
              assertThat(context).doesNotHaveBean("eventTransportAppQueueBinding");
              assertThat(context).doesNotHaveBean("eventTransportAppQueueDeadLetter");
            });
  }

  @Test
  @DisplayName("与 EventHub 装配同 context：Task 1 TransportBindings 自动收编 rabbit 发布桥/订阅桥")
  void alongsideEventHub_bindingsCollectRabbitTransport() {
    new ApplicationContextRunner()
        .withConfiguration(
            AutoConfigurations.of(
                EventHubAutoConfiguration.class, RabbitTransportAutoConfiguration.class))
        .withPropertyValues(
            "wxcount.event.transport.rabbitmq.uri=amqp://guest:guest@localhost:5672/%2F")
        .run(
            context -> {
              assertThat(context).hasSingleBean(TransportBindings.class);
              TransportBindings bindings = context.getBean(TransportBindings.class);
              assertThat(bindings.publisher()).isPresent();
              assertThat(bindings.publisher().get()).isInstanceOf(RabbitTransportPublisher.class);
              assertThat(bindings.subscriber()).isPresent();
              assertThat(bindings.subscriber().get()).isInstanceOf(RabbitTransportSubscriber.class);
            });
  }

  @Test
  @DisplayName("缺省值：exchange = wxcount-iam.events（plan 契约值）")
  void defaults_exchangeIsPlanContractValue() {
    assertThat(new RabbitTransportProperties().getExchange()).isEqualTo("wxcount-iam.events");
  }
}
