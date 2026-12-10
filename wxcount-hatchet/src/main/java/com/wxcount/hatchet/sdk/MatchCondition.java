/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

public sealed interface MatchCondition {

  record ParentOverrideCondition(
      String parent, ConditionAction action, String expression, String orGroupId)
      implements MatchCondition {

    public ParentOverrideCondition {
      if (parent == null || parent.isBlank()) {
        throw new HatchetArgumentException(
            "parent must not be null or blank (ParentOverrideCondition)");
      }
      if (action == null) {
        throw new HatchetArgumentException("action must not be null (ParentOverrideCondition)");
      }
      if (expression == null || expression.isBlank()) {
        throw new HatchetArgumentException(
            "expression must not be null or blank (ParentOverrideCondition)");
      }
      orGroupId = orGroupId == null ? "" : orGroupId;
    }
  }

  record SleepCondition(String duration, String orGroupId) implements MatchCondition {

    public SleepCondition {
      if (duration == null || duration.isBlank()) {
        throw new HatchetArgumentException("duration must not be null or blank (SleepCondition)");
      }
      orGroupId = orGroupId == null ? "" : orGroupId;
    }
  }

  record UserEventCondition(String eventKey, String scope, String orGroupId)
      implements MatchCondition {

    public UserEventCondition {
      if (eventKey == null || eventKey.isBlank()) {
        throw new HatchetArgumentException(
            "eventKey must not be null or blank (UserEventCondition)");
      }
      scope = scope == null ? "" : scope;
      orGroupId = orGroupId == null ? "" : orGroupId;
    }
  }

  enum ConditionAction {

    SKIP,

    CANCEL
  }
}
