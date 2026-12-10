/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.embedding;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "wxcount.framework.embedding")
public class EmbeddingClientProperties {

  private boolean enabled = true;

  private int maxTokensPerBatch = 1200;

  private double requestsPerMinute = 500;

  private double tokensPerMinute = 1_000_000;

  private int maxConcurrentBatches = 4;
}
