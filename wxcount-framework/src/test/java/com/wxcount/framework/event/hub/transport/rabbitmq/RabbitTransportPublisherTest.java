/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub.transport.rabbitmq;

import com.wxcount.common.json.JacksonHelper;
import com.wxcount.framework.event.hub.EventEnvelope;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

class RabbitTransportPublisherTest {

  private final RabbitTemplate rabbitTemplate = Mockito.mock(RabbitTemplate.class);

  @Test
  @DisplayName(
      "publish: exchange from config, routing key = evt.<type>.<tenant>, body is envelope JSON")
  void publish_sendsEnvelopeJsonWithContractRoutingKey() {
    RabbitTransportProperties properties = new RabbitTransportProperties();
    RabbitTransportPublisher publisher = new RabbitTransportPublisher(rabbitTemplate, properties);
    EventEnvelope evt =
        new EventEnvelope(
            "evt-id-1",
            "tenant.provisioned",
            "tenant_a",
            Instant.parse("2026-09-27T01:02:03Z"),
            JacksonHelper.readTree("{\"code\":\"tenant_a\"}"));

    publisher.publish(evt);

    ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
    verify(rabbitTemplate)
        .send(eq("wxcount-iam.events"), eq("evt.tenant.provisioned.tenant_a"), captor.capture());
    Message sent = captor.getValue();
    assertThat(sent.getMessageProperties().getContentType())
        .isEqualTo(MessageProperties.CONTENT_TYPE_JSON);
    assertThat(sent.getMessageProperties().getMessageId()).isEqualTo("evt-id-1");
    EventEnvelope roundTripped = JacksonHelper.from(sent.getBody(), EventEnvelope.class);
    assertThat(roundTripped.eventId()).isEqualTo("evt-id-1");
    assertThat(roundTripped.type()).isEqualTo("tenant.provisioned");
    assertThat(roundTripped.tenant()).isEqualTo("tenant_a");
    assertThat(roundTripped.occurredAt()).isEqualTo(Instant.parse("2026-09-27T01:02:03Z"));
  }

  @Test
  @DisplayName(
      "exchange name overridable via config (non-wxcount-iam consumers pick their own name)")
  void publish_usesConfiguredExchange() {
    RabbitTransportProperties properties = new RabbitTransportProperties();
    properties.setExchange("other.events");
    RabbitTransportPublisher publisher = new RabbitTransportPublisher(rabbitTemplate, properties);

    publisher.publish(envelopeWithPayload());

    verify(rabbitTemplate).send(eq("other.events"), anyString(), any(Message.class));
  }

  @Test
  @DisplayName("routing key convention: evt.<type>.<tenant>")
  void routingKey_followsContract() {
    assertThat(RabbitTransportPublisher.routingKey(envelopeWithPayload()))
        .isEqualTo("evt.acl.changed.tenant_b");
  }

  @Test
  @DisplayName(
      "publish failure throws synchronously (exception contract: unreachable MQ propagates as-is via AmqpException, no swallow, no retry)")
  void publish_propagatesFailureSynchronously() {
    RabbitTransportPublisher publisher =
        new RabbitTransportPublisher(rabbitTemplate, new RabbitTransportProperties());
    doThrow(new AmqpException("broker unreachable"))
        .when(rabbitTemplate)
        .send(anyString(), anyString(), any());

    assertThatThrownBy(() -> publisher.publish(envelopeWithPayload()))
        .isInstanceOf(AmqpException.class)
        .hasMessage("broker unreachable");
  }

  private static EventEnvelope envelopeWithPayload() {
    JsonNode payload = JacksonHelper.readTree("{\"subject\":\"u-1\"}");
    return new EventEnvelope(
        "evt-id-2", "acl.changed", "tenant_b", Instant.parse("2026-09-27T00:00:00Z"), payload);
  }
}
