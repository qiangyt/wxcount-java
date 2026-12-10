/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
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
  @DisplayName(
      "uri configured -> full set assembled, publish/subscribe bridges exposed as SPI interfaces")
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
  @DisplayName("uri not configured -> no beans produced (no-transport default)")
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
  @DisplayName("explicit vhost key overrides the uri-embedded vhost")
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
  @DisplayName("no explicit vhost key -> use the uri-embedded vhost")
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
  @DisplayName(
      "app-queue configured -> queue (durable + dead-letter args) + evt.# binding + dead-letter queue assembled, same args as dynamic path")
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
  @DisplayName(
      "no app-queue -> queue topology beans not assembled (dynamic queue declared by subscribe)")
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
  @DisplayName(
      "same context as EventHub assembly: Task 1 TransportBindings auto-collects rabbit publish/subscribe bridges")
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
  @DisplayName("default: exchange = wxcount-iam.events (plan contract value)")
  void defaults_exchangeIsPlanContractValue() {
    assertThat(new RabbitTransportProperties().getExchange()).isEqualTo("wxcount-iam.events");
  }
}
