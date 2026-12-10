/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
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
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class RabbitTransportSubscriberTest {

  private final Channel channel = mock(Channel.class);

  private RabbitTransportSubscriber newSubscriber() {
    return new RabbitTransportSubscriber(
        mock(org.springframework.amqp.rabbit.connection.ConnectionFactory.class),
        mock(org.springframework.amqp.rabbit.core.RabbitAdmin.class),
        new RabbitTransportProperties());
  }

  @Test
  @DisplayName("handler 正常返回 → basicAck")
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
  @DisplayName("首投失败（未重投）→ basicNack requeue=true")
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
  @DisplayName("重投仍失败（已重投）→ basicNack requeue=false → 死信")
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
  @DisplayName("信封反序列化失败（坏消息）→ 与 handler 异常同路径：首投 requeue")
  void consume_malformedEnvelope_requeuesLikeHandlerFailure() throws IOException {
    Message message = new Message("not-json".getBytes(), props(false, 5L));

    newSubscriber().consumeMessage("q", env -> {}, message, channel);

    verify(channel).basicNack(5L, false, true);
  }

  @Test
  @DisplayName("恢复路径：首投失败 requeue、重投成功 ACK → handler 收到信封（两次投递）")
  void consume_recoveredOnRedelivery_acks() throws IOException {
    AtomicInteger attempts = new AtomicInteger();
    AtomicReference<EventEnvelope> received = new AtomicReference<>();
    RabbitTransportSubscriber subscriber = newSubscriber();

    subscriber.consumeMessage(
        "q",
        env -> {
          if (attempts.incrementAndGet() == 1) {
            throw new IllegalStateException("首投失败");
          }
          received.set(env);
        },
        envelopeMessage("evt-2", false, 9L),
        channel);

    subscriber.consumeMessage(
        "q",
        env -> {
          if (attempts.incrementAndGet() == 1) {
            throw new IllegalStateException("首投失败");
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
  @DisplayName("拓扑命名单一推导源：死信 exchange = <exchange>.dlx，死信队列 = <queue>.dlq")
  void topologyNaming_derivedConsistently() {
    assertThat(RabbitTransportSubscriber.deadLetterExchangeName("wxcount-iam.events"))
        .isEqualTo("wxcount-iam.events.dlx");
    assertThat(RabbitTransportSubscriber.deadLetterQueueName("dispatch.s1"))
        .isEqualTo("dispatch.s1.dlq");
  }

  @Test
  @DisplayName("主队列死信参数指向 DLX + 本队列专属死信 routing key")
  void mainQueue_carriesDeadLetterArguments() {
    var queue = RabbitTransportSubscriber.newMainQueue("dispatch.s1", "wxcount-iam.events.dlx");

    assertThat(queue.isDurable()).isTrue();
    assertThat(queue.getArguments())
        .containsEntry("x-dead-letter-exchange", "wxcount-iam.events.dlx")
        .containsEntry("x-dead-letter-routing-key", "dispatch.s1.dlq");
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
