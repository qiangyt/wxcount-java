/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public record WorkflowDefinition(
    String name,
    String version,
    String cron,
    List<String> events,
    List<StepDefinition> steps,
    WorkflowPolicy policy,
    String kind,
    String onFailureStep,
    String stickyStrategy,
    String idempotencyKey,
    List<DefaultFilters> defaultFilters,
    EvictionPolicy evictionPolicy) {

  public WorkflowDefinition {
    if (cron == null) {
      cron = "";
    }
    events = events == null ? List.of() : List.copyOf(events);
    steps = List.copyOf(steps);
    if (policy == null) {
      policy = new WorkflowPolicy(null, null, null, null);
    }
    kind = kind == null ? "FUNCTION" : kind;
    onFailureStep = onFailureStep == null ? "" : onFailureStep;
    stickyStrategy = stickyStrategy == null ? "" : stickyStrategy;
    idempotencyKey = idempotencyKey == null ? "" : idempotencyKey;
    defaultFilters = defaultFilters == null ? List.of() : List.copyOf(defaultFilters);
    evictionPolicy = evictionPolicy == null ? EvictionPolicy.defaultPolicy() : evictionPolicy;
  }
}
