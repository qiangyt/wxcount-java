/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub.transport.rabbitmq;

import com.wxcount.common.json.JacksonHelper;
import com.wxcount.framework.event.hub.EventEnvelope;
import com.wxcount.framework.event.hub.transport.TransportPublisher;
import java.util.Date;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

public class RabbitTransportPublisher implements TransportPublisher {

  private static final String ROUTING_KEY_PREFIX = "evt.";

  private final RabbitTemplate rabbitTemplate;

  private final String exchange;

  public RabbitTransportPublisher(
      RabbitTemplate rabbitTemplate, RabbitTransportProperties properties) {
    this.rabbitTemplate = rabbitTemplate;
    this.exchange = properties.getExchange();
  }

  @Override
  public void publish(EventEnvelope evt) {
    MessageProperties props = new MessageProperties();
    props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
    props.setMessageId(evt.eventId());
    props.setTimestamp(Date.from(evt.occurredAt()));
    rabbitTemplate.send(
        exchange, routingKey(evt), new Message(JacksonHelper.bytes(evt, false), props));
  }

  static String routingKey(EventEnvelope evt) {
    return ROUTING_KEY_PREFIX + evt.type() + "." + evt.tenant();
  }
}
