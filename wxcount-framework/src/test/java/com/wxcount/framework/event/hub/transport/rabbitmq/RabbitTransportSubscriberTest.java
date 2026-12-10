/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub.transport.rabbitmq;

import com.rabbitmq.client.Channel;
import com.wxcount.common.json.JacksonHelper;
import com.wxcount.framework.event.hub.EventEnvelope;
import java.io.IOException;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.Mockito;
import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.amqp.rabbit.listener.api.ChannelAwareMessageListener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RabbitTransportSubscriberTest {

  private final Channel channel = mock(Channel.class);

  private RabbitTransportSubscriber newSubscriber() {
    return new RabbitTransportSubscriber(
        mock(org.springframework.amqp.rabbit.connection.ConnectionFactory.class),
        mock(org.springframework.amqp.rabbit.core.RabbitAdmin.class),
        new RabbitTransportProperties());
  }

  @Test
  @DisplayName("handler returns normally -> basicAck")
  void consume_handlerSucceeds_acks() throws IOException {
    AtomicReference<EventEnvelope> received = new AtomicReference<>();
    Message message = envelopeMessage("evt-ok-1", false, 7L);

    newSubscriber().consumeMessage("q", received::set, message, channel);

    verify(channel).basicAck(7L, false);
    verify(channel, never())
        .basicNack(
            org.mockito.ArgumentMatchers.anyLong(),
            org.mockito.ArgumentMatchers.anyBoolean(),
            org.mockito.ArgumentMatchers.anyBoolean());
    assertThat(received.get().eventId()).isEqualTo("evt-ok-1");
  }

  @Test
  @DisplayName("first delivery fails (not redelivered) -> basicNack requeue=true")
  void consume_firstFailure_requeues() throws IOException {
    Message message = envelopeMessage("evt-1", false, 3L);

    newSubscriber()
        .consumeMessage(
            "q",
            env -> {
              throw new IllegalStateException("boom");
            },
            message,
            channel);

    verify(channel).basicNack(3L, false, true);
    verify(channel, never())
        .basicAck(
            org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyBoolean());
  }

  @Test
  @DisplayName(
      "redelivery still fails (already redelivered) -> basicNack requeue=false -> dead-letter")
  void consume_failureAfterRedelivery_deadLetters() throws IOException {
    Message message = envelopeMessage("evt-1", true, 4L);

    newSubscriber()
        .consumeMessage(
            "q",
            env -> {
              throw new IllegalStateException("boom");
            },
            message,
            channel);

    verify(channel).basicNack(4L, false, false);
  }

  @Test
  @DisplayName(
      "envelope deserialization fails (bad message) -> same path as handler failure: first delivery requeue")
  void consume_malformedEnvelope_requeuesLikeHandlerFailure() throws IOException {
    Message message = new Message("not-json".getBytes(), props(false, 5L));

    newSubscriber().consumeMessage("q", env -> {}, message, channel);

    verify(channel).basicNack(5L, false, true);
  }

  @Test
  @DisplayName(
      "recovery path: first delivery fails and requeues, redelivery succeeds and ACKs -> handler receives envelope (two deliveries)")
  void consume_recoveredOnRedelivery_acks() throws IOException {
    AtomicInteger attempts = new AtomicInteger();
    AtomicReference<EventEnvelope> received = new AtomicReference<>();
    RabbitTransportSubscriber subscriber = newSubscriber();

    subscriber.consumeMessage(
        "q",
        env -> {
          if (attempts.incrementAndGet() == 1) {
            throw new IllegalStateException("first delivery failed");
          }
          received.set(env);
        },
        envelopeMessage("evt-2", false, 9L),
        channel);

    subscriber.consumeMessage(
        "q",
        env -> {
          if (attempts.incrementAndGet() == 1) {
            throw new IllegalStateException("first delivery failed");
          }
          received.set(env);
        },
        envelopeMessage("evt-2", true, 9L),
        channel);

    org.mockito.Mockito.inOrder(channel).verify(channel).basicNack(9L, false, true);
    verify(channel).basicAck(9L, false);
    assertThat(received.get().eventId()).isEqualTo("evt-2");
    assertThat(attempts.get()).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "topology naming single derivation source: dead-letter exchange = <exchange>.dlx, dead-letter queue = <queue>.dlq")
  void topologyNaming_derivedConsistently() {
    assertThat(RabbitTransportSubscriber.deadLetterExchangeName("wxcount-iam.events"))
        .isEqualTo("wxcount-iam.events.dlx");
    assertThat(RabbitTransportSubscriber.deadLetterQueueName("dispatch.s1"))
        .isEqualTo("dispatch.s1.dlq");
  }

  @Test
  @DisplayName(
      "main queue dead-letter args point to DLX + this queue's dedicated dead-letter routing key")
  void mainQueue_carriesDeadLetterArguments() {
    var queue = RabbitTransportSubscriber.newMainQueue("dispatch.s1", "wxcount-iam.events.dlx");

    assertThat(queue.isDurable()).isTrue();
    assertThat(queue.getArguments())
        .containsEntry("x-dead-letter-exchange", "wxcount-iam.events.dlx")
        .containsEntry("x-dead-letter-routing-key", "dispatch.s1.dlq");
  }

  @Test
  @DisplayName(
      "subscribe: container serial config (manual ACK / prefetch 1 / single consumer) + start")
  void subscribe_configuresSerialManualAckContainerAndStartsIt() throws Exception {
    RabbitAdmin admin = mock(RabbitAdmin.class);
    try (MockedConstruction<SimpleMessageListenerContainer> constructed =
        Mockito.mockConstruction(SimpleMessageListenerContainer.class)) {
      RabbitTransportSubscriber subscriber =
          new RabbitTransportSubscriber(
              mock(ConnectionFactory.class), admin, new RabbitTransportProperties());

      subscriber.subscribe("dispatch.s1", env -> {});

      assertThat(constructed.constructed()).hasSize(1);
      SimpleMessageListenerContainer container = constructed.constructed().get(0);
      verify(container).setQueueNames("dispatch.s1");
      verify(container).setAcknowledgeMode(AcknowledgeMode.MANUAL);
      verify(container).setPrefetchCount(1);
      verify(container).setConcurrentConsumers(1);
      ArgumentCaptor<ChannelAwareMessageListener> listener =
          ArgumentCaptor.forClass(ChannelAwareMessageListener.class);
      verify(container).setMessageListener(listener.capture());
      verify(container).start();

      listener.getValue().onMessage(envelopeMessage("evt-wire", false, 11L), channel);
      verify(channel).basicAck(11L, false);
    }
  }

  @Test
  @DisplayName(
      "subscribe: topology declaration - DLX/dead-letter queue first, main queue dead-letter args + evt.# binding last")
  void subscribe_declaresDeadLetterTopologyBeforeMainQueue() {
    RabbitAdmin admin = mock(RabbitAdmin.class);
    try (MockedConstruction<SimpleMessageListenerContainer> constructed =
        Mockito.mockConstruction(SimpleMessageListenerContainer.class)) {
      new RabbitTransportSubscriber(
              mock(ConnectionFactory.class), admin, new RabbitTransportProperties())
          .subscribe("dispatch.s1", env -> {});

      verify(admin).initialize();
      ArgumentCaptor<DirectExchange> dlxCaptor = ArgumentCaptor.forClass(DirectExchange.class);
      verify(admin).declareExchange(dlxCaptor.capture());
      assertThat(dlxCaptor.getValue().getName()).isEqualTo("wxcount-iam.events.dlx");
      assertThat(dlxCaptor.getValue().isDurable()).isTrue();

      ArgumentCaptor<Queue> queues = ArgumentCaptor.forClass(Queue.class);
      verify(admin, times(2)).declareQueue(queues.capture());
      Queue deadLetterQueue = queues.getAllValues().get(0);
      Queue mainQueue = queues.getAllValues().get(1);
      assertThat(deadLetterQueue.getName()).isEqualTo("dispatch.s1.dlq");
      assertThat(mainQueue.getName()).isEqualTo("dispatch.s1");
      assertThat(mainQueue.getArguments())
          .containsEntry("x-dead-letter-exchange", "wxcount-iam.events.dlx")
          .containsEntry("x-dead-letter-routing-key", "dispatch.s1.dlq");

      ArgumentCaptor<Binding> bindings = ArgumentCaptor.forClass(Binding.class);
      verify(admin, times(2)).declareBinding(bindings.capture());
      Binding deadLetterBinding = bindings.getAllValues().get(0);
      Binding eventBinding = bindings.getAllValues().get(1);
      assertThat(deadLetterBinding.getExchange()).isEqualTo("wxcount-iam.events.dlx");
      assertThat(deadLetterBinding.getDestination()).isEqualTo("dispatch.s1.dlq");
      assertThat(deadLetterBinding.getRoutingKey()).isEqualTo("dispatch.s1.dlq");
      assertThat(eventBinding.getExchange()).isEqualTo("wxcount-iam.events");
      assertThat(eventBinding.getDestination()).isEqualTo("dispatch.s1");
      assertThat(eventBinding.getRoutingKey()).isEqualTo("evt.#");
    }
  }

  @Test
  @DisplayName("destroy: stops every registered container in turn")
  void destroy_stopsAllRegisteredContainers() {
    RabbitAdmin admin = mock(RabbitAdmin.class);
    try (MockedConstruction<SimpleMessageListenerContainer> constructed =
        Mockito.mockConstruction(SimpleMessageListenerContainer.class)) {
      RabbitTransportSubscriber subscriber =
          new RabbitTransportSubscriber(
              mock(ConnectionFactory.class), admin, new RabbitTransportProperties());
      subscriber.subscribe("q1", env -> {});
      subscriber.subscribe("q2", env -> {});
      assertThat(constructed.constructed()).hasSize(2);

      subscriber.destroy();

      verify(constructed.constructed().get(0)).stop();
      verify(constructed.constructed().get(1)).stop();
    }
  }

  @Test
  @DisplayName(
      "destroy: one container failing to stop does not interrupt the rest of the cleanup (warn logged)")
  void destroy_containerStopFails_continuesRemainingContainers() {
    RabbitAdmin admin = mock(RabbitAdmin.class);
    try (MockedConstruction<SimpleMessageListenerContainer> constructed =
        Mockito.mockConstruction(SimpleMessageListenerContainer.class)) {
      RabbitTransportSubscriber subscriber =
          new RabbitTransportSubscriber(
              mock(ConnectionFactory.class), admin, new RabbitTransportProperties());
      subscriber.subscribe("q1", env -> {});
      subscriber.subscribe("q2", env -> {});
      SimpleMessageListenerContainer first = constructed.constructed().get(0);
      SimpleMessageListenerContainer second = constructed.constructed().get(1);
      doThrow(new IllegalStateException("stop failed")).when(first).stop();
      when(first.getQueueNames()).thenReturn(new String[] {"q1"});

      subscriber.destroy();

      verify(second).stop();
    }
  }

  private static Message envelopeMessage(String eventId, boolean redelivered, long deliveryTag) {
    EventEnvelope envelope =
        new EventEnvelope(
            eventId, "tenant.provisioned", "tenant_a", Instant.EPOCH, JacksonHelper.readTree("{}"));
    return new Message(JacksonHelper.bytes(envelope, false), props(redelivered, deliveryTag));
  }

  private static MessageProperties props(boolean redelivered, long deliveryTag) {
    MessageProperties props = new MessageProperties();
    props.setRedelivered(redelivered);
    props.setDeliveryTag(deliveryTag);
    return props;
  }
}
