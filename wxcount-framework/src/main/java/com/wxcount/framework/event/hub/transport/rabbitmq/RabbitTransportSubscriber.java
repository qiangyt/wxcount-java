/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub.transport.rabbitmq;

import com.rabbitmq.client.Channel;
import com.wxcount.common.json.JacksonHelper;
import com.wxcount.framework.event.hub.EventEnvelope;
import com.wxcount.framework.event.hub.transport.TransportSubscriber;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.amqp.rabbit.listener.api.ChannelAwareMessageListener;
import org.springframework.beans.factory.DisposableBean;

@Slf4j
public class RabbitTransportSubscriber implements TransportSubscriber, DisposableBean {

  private static final String BINDING_PATTERN_ALL = "evt.#";

  private static final String DEAD_LETTER_SUFFIX = ".dlx";

  private static final String DEAD_LETTER_QUEUE_SUFFIX = ".dlq";

  private final ConnectionFactory connectionFactory;

  private final RabbitAdmin amqpAdmin;

  private final RabbitTransportProperties properties;

  private final List<SimpleMessageListenerContainer> containers = new ArrayList<>();

  private final ReentrantLock lock = new ReentrantLock();

  public RabbitTransportSubscriber(
      ConnectionFactory connectionFactory,
      RabbitAdmin amqpAdmin,
      RabbitTransportProperties properties) {
    this.connectionFactory = connectionFactory;
    this.amqpAdmin = amqpAdmin;
    this.properties = properties;
  }

  @Override
  public void subscribe(String queue, Consumer<EventEnvelope> handler) {
    lock.lock();
    try {
      declareTopology(queue);
      SimpleMessageListenerContainer container =
          new SimpleMessageListenerContainer(connectionFactory);
      container.setQueueNames(queue);
      container.setAcknowledgeMode(AcknowledgeMode.MANUAL);
      container.setPrefetchCount(1);
      container.setConcurrentConsumers(1);
      container.setMessageListener(
          (ChannelAwareMessageListener)
              (message, channel) -> consumeMessage(queue, handler, message, channel));
      container.start();
      containers.add(container);
      log.info(
          "[event-hub] rabbit transport subscribed: queue={}, binding={}",
          queue,
          BINDING_PATTERN_ALL);
    } finally {
      lock.unlock();
    }
  }

  @Override
  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  public void destroy() {
    lock.lock();
    try {
      for (SimpleMessageListenerContainer container : containers) {
        try {
          container.stop();
        } catch (Exception e) {
          log.warn(
              "[event-hub] rabbit transport: container stop failed during shutdown: queues={}",
              (Object) container.getQueueNames(),
              e);
        }
      }
      containers.clear();
    } finally {
      lock.unlock();
    }
  }

  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  void consumeMessage(
      String queue, Consumer<EventEnvelope> handler, Message message, Channel channel)
      throws IOException {
    long deliveryTag = message.getMessageProperties().getDeliveryTag();
    try {
      EventEnvelope envelope = JacksonHelper.from(message.getBody(), EventEnvelope.class);
      handler.accept(envelope);
      channel.basicAck(deliveryTag, false);
    } catch (Exception e) {
      boolean redelivered = Boolean.TRUE.equals(message.getMessageProperties().isRedelivered());
      if (redelivered) {
        log.error(
            "[event-hub] rabbit transport: handler failed after redelivery, dead-lettering: queue={},"
                + " messageId={}, deliveryTag={}",
            queue,
            message.getMessageProperties().getMessageId(),
            deliveryTag,
            e);
        channel.basicNack(deliveryTag, false, false);
      } else {
        log.warn(
            "[event-hub] rabbit transport: handler failed, requeue once: queue={}, messageId={},"
                + " deliveryTag={}",
            queue,
            message.getMessageProperties().getMessageId(),
            deliveryTag,
            e);
        channel.basicNack(deliveryTag, false, true);
      }
    }
  }

  private void declareTopology(String queue) {
    amqpAdmin.initialize();
    String dlx = deadLetterExchangeName(properties.getExchange());
    amqpAdmin.declareExchange(newDeadLetterExchange(dlx));
    Queue deadLetterQueue = newDeadLetterQueue(queue);
    amqpAdmin.declareQueue(deadLetterQueue);
    amqpAdmin.declareBinding(newDeadLetterBinding(deadLetterQueue, dlx));
    Queue mainQueue = newMainQueue(queue, dlx);
    amqpAdmin.declareQueue(mainQueue);
    amqpAdmin.declareBinding(newEventBinding(mainQueue, properties.getExchange()));
  }

  static String deadLetterExchangeName(String exchange) {
    return exchange + DEAD_LETTER_SUFFIX;
  }

  static String deadLetterQueueName(String queue) {
    return queue + DEAD_LETTER_QUEUE_SUFFIX;
  }

  static TopicExchange newTopicExchange(String exchange) {
    return ExchangeBuilder.topicExchange(exchange).durable(true).build();
  }

  static DirectExchange newDeadLetterExchange(String deadLetterExchange) {
    return ExchangeBuilder.directExchange(deadLetterExchange).durable(true).build();
  }

  static Queue newMainQueue(String queue, String deadLetterExchange) {
    return QueueBuilder.durable(queue)
        .deadLetterExchange(deadLetterExchange)
        .deadLetterRoutingKey(deadLetterQueueName(queue))
        .build();
  }

  static Queue newDeadLetterQueue(String queue) {
    return QueueBuilder.durable(deadLetterQueueName(queue)).build();
  }

  static Binding newEventBinding(Queue queue, String exchange) {
    return BindingBuilder.bind(queue).to(newTopicExchange(exchange)).with(BINDING_PATTERN_ALL);
  }

  static Binding newDeadLetterBinding(Queue deadLetterQueue, String deadLetterExchange) {
    return BindingBuilder.bind(deadLetterQueue)
        .to(newDeadLetterExchange(deadLetterExchange))
        .with(deadLetterQueue.getName());
  }
}
