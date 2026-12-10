/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import com.fasterxml.jackson.annotation.JsonProperty;

public record WorkflowRunsMetricsDto(Counts counts) {

  public record Counts(
      @JsonProperty("PENDING") Long pending,
      @JsonProperty("RUNNING") Long running,
      @JsonProperty("SUCCEEDED") Long succeeded,
      @JsonProperty("FAILED") Long failed,
      @JsonProperty("QUEUED") Long queued,
      @JsonProperty("CANCELLED") Long cancelled) {}
}
