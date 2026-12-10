/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub.transport.rabbitmq;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "wxcount.event.transport.rabbitmq")
public class RabbitTransportProperties {

  private String uri;

  private String vhost;

  private String exchange = "wxcount-iam.events";

  private String appQueue;
}
