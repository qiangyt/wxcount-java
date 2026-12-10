/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.llm;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.embedding.EmbeddingModel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmbeddingModelContractTest {

  @Mock private EmbeddingModel embeddingModel;

  @Test
  @DisplayName("embed(String) returns float[] vector")
  void embed_returnsVector() {
    float[] vector = {0.1f, 0.2f, 0.3f};
    when(embeddingModel.embed(anyString())).thenReturn(vector);

    float[] result = embeddingModel.embed("hello");

    assertThat(result).containsExactly(vector);
  }

  @Test
  @DisplayName("embed(List<String>) returns list of vectors, count matches input")
  void embed_returnsBatchVectors() {
    float[] v1 = {0.1f, 0.2f};
    float[] v2 = {0.3f, 0.4f};
    when(embeddingModel.embed(any(List.class))).thenReturn(List.of(v1, v2));

    List<float[]> result = embeddingModel.embed(List.of("hello", "world"));

    assertThat(result).hasSize(2);
    assertThat(result.get(0)).containsExactly(v1);
    assertThat(result.get(1)).containsExactly(v2);
  }
}
