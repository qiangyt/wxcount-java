/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "wxcount.event.hub")
public class EventHubProperties {

  private boolean enabled = true;

  private int asyncCorePoolSize = 2;

  private int asyncMaxPoolSize = 8;

  private int asyncQueueCapacity = 256;

  private int maxChainDepth = 8;
}
