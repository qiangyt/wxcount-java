/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.embedding;

import com.knuddels.jtokkit.api.Encoding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(

    afterName =
        "org.springframework.ai.model.openai.autoconfigure.OpenAiEmbeddingAutoConfiguration")

@ConditionalOnClass({EmbeddingModel.class, Encoding.class})
@ConditionalOnBean(EmbeddingModel.class)
@ConditionalOnProperty(
    prefix = "wxcount.framework.embedding",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
@EnableConfigurationProperties(EmbeddingClientProperties.class)
public class EmbeddingClientAutoConfiguration {

  @Bean
  @ConditionalOnMissingBean
  public RateGate embeddingRateGate(EmbeddingClientProperties properties) {
    return new RateGate.GuavaRateGate(
        properties.getRequestsPerMinute(), properties.getTokensPerMinute());
  }

  @Bean
  @ConditionalOnMissingBean
  public EmbeddingClient embeddingClient(
      EmbeddingModel embeddingModel, RateGate rateGate, EmbeddingClientProperties properties) {
    return new SpringAiEmbeddingClient(embeddingModel, rateGate, properties);
  }
}
