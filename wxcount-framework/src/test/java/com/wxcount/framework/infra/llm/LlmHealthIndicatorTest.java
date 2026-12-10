/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.llm;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.health.contributor.Status;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LlmHealthIndicatorTest {

  @Mock private ChatModel chatModel;
  @Mock private EmbeddingModel embeddingModel;

  private LlmHealthIndicator healthIndicator;

  @BeforeEach
  void setUp() {
    healthIndicator =
        new LlmHealthIndicator(chatModel, embeddingModel, null, Duration.ofSeconds(2));
  }

  @Test
  @DisplayName(
      "returns UP when both chat and embedding probes succeed, details contain chat/embedding OK")
  void healthUp_whenBothProbesSucceed() {
    when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of()));
    when(embeddingModel.embed(any(String.class))).thenReturn(new float[] {1.0f, 2.0f});

    var health = healthIndicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.UP);
    assertThat(health.getDetails()).containsEntry("chat", "OK").containsEntry("embedding", "OK");
  }

  @Test
  @DisplayName(
      "returns DOWN when chat probe throws, details.chat contains error info, embedding still OK")
  void healthDown_whenChatProbeFails() {
    when(chatModel.call(any(Prompt.class))).thenThrow(new RuntimeException("connection refused"));
    when(embeddingModel.embed(any(String.class))).thenReturn(new float[] {1.0f});

    var health = healthIndicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails().get("chat").toString()).contains("connection refused");
    assertThat(health.getDetails().get("embedding")).isEqualTo("OK");
  }

  @Test
  @DisplayName(
      "returns DOWN when embedding probe throws, details.embedding contains error info, chat still OK")
  void healthDown_whenEmbeddingProbeFails() {
    when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of()));
    when(embeddingModel.embed(any(String.class)))
        .thenThrow(new RuntimeException("model not found"));

    var health = healthIndicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails().get("chat")).isEqualTo("OK");
    assertThat(health.getDetails().get("embedding").toString()).contains("model not found");
  }

  @Test
  @DisplayName("returns DOWN when chat probe times out, details.chat contains timeout")
  void healthDown_whenChatProbeTimeout() {
    healthIndicator =
        new LlmHealthIndicator(chatModel, embeddingModel, null, Duration.ofMillis(50));
    when(chatModel.call(any(Prompt.class)))
        .thenAnswer(
            inv -> {
              Thread.sleep(2000);
              return new ChatResponse(List.of());
            });
    when(embeddingModel.embed(any(String.class))).thenReturn(new float[] {1.0f});

    var health = healthIndicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails().get("chat").toString()).contains("timeout");
  }

  @Test
  @DisplayName("when probeModel configured, probe builds Prompt via that model and returns UP")
  void healthUp_whenProbeModelConfigured() {
    healthIndicator =
        new LlmHealthIndicator(chatModel, embeddingModel, "cheap-alias", Duration.ofSeconds(2));
    when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of()));
    when(embeddingModel.embed(any(String.class))).thenReturn(new float[] {1.0f});

    var health = healthIndicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.UP);

  }
}
