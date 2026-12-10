/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetErrorCode;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.MatchCondition;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ConditionsValidator {

  private ConditionsValidator() {}

  @SuppressWarnings({
    "PMD.CyclomaticComplexity",
    "PMD.CognitiveComplexity",
    "PMD.UseConcurrentHashMap"
  })
  public static void validate(
      String workflowName,
      String stepId,
      List<MatchCondition> conditions,
      Set<String> knownReadableIds) {
    if (conditions == null) {
      throw new HatchetArgumentException("conditions must not be null");
    }
    if (knownReadableIds == null) {
      throw new HatchetArgumentException("knownReadableIds must not be null");
    }
    if (conditions.isEmpty()) {
      return;
    }

    Map<String, MatchCondition.ConditionAction> groupAction = new HashMap<>();
    for (MatchCondition condition : conditions) {
      if (condition instanceof MatchCondition.ParentOverrideCondition poc) {
        String gid = poc.orGroupId();
        if (gid.isEmpty()) {
          continue;
        }
        MatchCondition.ConditionAction existing = groupAction.get(gid);
        if (existing == null) {
          groupAction.put(gid, poc.action());
        } else if (existing != poc.action()) {
          String detail =
              "condition group '"
                  + gid
                  + "' has inconsistent actions: "
                  + existing
                  + " and "
                  + poc.action()
                  + " in step '"
                  + stepId
                  + "' of workflow '"
                  + workflowName
                  + "'";
          throw new HatchetStateException(
              HatchetErrorCode.CONDITION_GROUP_INVALID,
              detail,
              new Object[] {gid, existing, poc.action(), stepId, workflowName});
        }
      }
    }

    for (MatchCondition condition : conditions) {
      if (condition instanceof MatchCondition.ParentOverrideCondition poc
          && !knownReadableIds.contains(poc.parent())) {
        throw new HatchetStateException(
            HatchetErrorCode.CONDITION_ORPHANED,
            "parent step '"
                + poc.parent()
                + "' not found in workflow '"
                + workflowName
                + "' (referenced by step '"
                + stepId
                + "')");
      }
    }
  }
}
