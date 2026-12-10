/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.llm;

import java.time.Duration;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(

    afterName = {
      "org.springframework.ai.model.openai.autoconfigure.OpenAiChatAutoConfiguration",
      "org.springframework.ai.model.openai.autoconfigure.OpenAiEmbeddingAutoConfiguration"
    })
@ConditionalOnClass({ChatModel.class, EmbeddingModel.class})
@ConditionalOnProperty(
    prefix = "wxcount.framework.llm",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
@EnableConfigurationProperties(LlmProperties.class)
public class LlmAutoConfiguration {

  @Bean
  @ConditionalOnBean({ChatModel.class, EmbeddingModel.class})
  @ConditionalOnMissingBean
  public LlmHealthIndicator llmHealthIndicator(
      ChatModel chatModel, EmbeddingModel embeddingModel, LlmProperties properties) {
    LlmProperties.Health health = properties.getHealth();
    return new LlmHealthIndicator(
        chatModel,
        embeddingModel,
        health.getProbeModel(),
        Duration.ofSeconds(health.getTimeoutSeconds()));
  }
}
