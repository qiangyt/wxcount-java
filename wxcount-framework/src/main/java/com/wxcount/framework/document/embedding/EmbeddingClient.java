/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.embedding;

import java.util.List;

public interface EmbeddingClient {

  float[] embed(String text);

  List<float[]> embedAll(List<String> texts);

  default String getModelName() {
    return null;
  }
}
