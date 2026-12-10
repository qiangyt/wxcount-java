/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.llm;

import com.wxcount.framework.infra.health.AbstractHealthProbeIndicator;
import java.time.Duration;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;

public class LlmHealthIndicator extends AbstractHealthProbeIndicator {

  static final String PROBE_PROMPT = "ping";

  private final ChatModel chatModel;
  private final EmbeddingModel embeddingModel;
  private final String probeModel;

  public LlmHealthIndicator(
      ChatModel chatModel, EmbeddingModel embeddingModel, String probeModel, Duration timeout) {
    super(timeout);
    this.chatModel = chatModel;
    this.embeddingModel = embeddingModel;
    this.probeModel = probeModel;
    registerProbe("chat", this::chatProbe);
    registerProbe("embedding", this::embeddingProbe);
  }

  private Void chatProbe() {
    chatModel.call(probePrompt());
    return null;
  }

  private Void embeddingProbe() {
    embeddingModel.embed(PROBE_PROMPT);
    return null;
  }

  private Prompt probePrompt() {
    if (probeModel == null || probeModel.isBlank()) {
      return new Prompt(PROBE_PROMPT);
    }
    return new Prompt(PROBE_PROMPT, ChatOptions.builder().model(probeModel).build());
  }
}
