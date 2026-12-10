/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.es;

import java.time.Duration;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "wxcount.infra.es")
public class EsProperties {

  private int threadPoolSize = Math.min(Runtime.getRuntime().availableProcessors() * 2, 32);

  private Duration healthTimeout = Duration.ofSeconds(5);
}
