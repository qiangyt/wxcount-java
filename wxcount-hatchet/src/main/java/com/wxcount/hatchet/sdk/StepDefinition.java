/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public record StepDefinition(
    String actionId,
    int order,
    StepPolicy policy,
    List<String> parents,
    String readableId,
    boolean durable,
    List<MatchCondition> conditions) {

  public StepDefinition {
    parents = parents == null ? List.of() : List.copyOf(parents);
    readableId = (readableId == null || readableId.isEmpty()) ? actionId : readableId;
    conditions = conditions == null ? List.of() : List.copyOf(conditions);
  }

  public StepDefinition(
      String actionId,
      int order,
      StepPolicy policy,
      List<String> parents,
      String readableId,
      boolean durable) {
    this(actionId, order, policy, parents, readableId, durable, List.of());
  }

  public StepDefinition(
      String actionId, int order, StepPolicy policy, List<String> parents, String readableId) {
    this(actionId, order, policy, parents, readableId, false);
  }

  public StepDefinition(String actionId, int order, StepPolicy policy, List<String> parents) {
    this(actionId, order, policy, parents, actionId, false);
  }

  public StepDefinition(String actionId, int order, StepPolicy policy) {
    this(actionId, order, policy, List.of(), actionId, false);
  }

  public StepDefinition(String actionId, int order) {
    this(actionId, order, new StepPolicy(null, null, null, null));
  }
}
