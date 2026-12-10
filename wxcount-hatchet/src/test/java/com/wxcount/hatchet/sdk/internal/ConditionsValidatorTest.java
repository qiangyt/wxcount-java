/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetErrorCode;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.MatchCondition;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConditionsValidatorTest {

  private static final String WF = "test-wf";
  private static final String STEP = "test-step";

  @Test
  void validate_emptyConditions_shouldPass() {
    assertThatCode(() -> ConditionsValidator.validate(WF, STEP, List.of(), Set.of()))
        .doesNotThrowAnyException();
  }

  @Test
  void validate_sameGroupSkipAndSkip_shouldPass() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.ParentOverrideCondition(
                "pA", MatchCondition.ConditionAction.SKIP, "exprA", "g1"),
            new MatchCondition.ParentOverrideCondition(
                "pB", MatchCondition.ConditionAction.SKIP, "exprB", "g1"));

    assertThatCode(() -> ConditionsValidator.validate(WF, STEP, conditions, Set.of("pA", "pB")))
        .doesNotThrowAnyException();
  }

  @Test
  void validate_parentExists_shouldPass() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.ParentOverrideCondition(
                "knownParent", MatchCondition.ConditionAction.SKIP, "expr", ""));

    assertThatCode(() -> ConditionsValidator.validate(WF, STEP, conditions, Set.of("knownParent")))
        .doesNotThrowAnyException();
  }

  @Test
  void validate_twoEmptyGroupIdSkipAndCancel_shouldPass() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.ParentOverrideCondition(
                "pA", MatchCondition.ConditionAction.SKIP, "exprA", ""),
            new MatchCondition.ParentOverrideCondition(
                "pB", MatchCondition.ConditionAction.CANCEL, "exprB", ""));

    assertThatCode(() -> ConditionsValidator.validate(WF, STEP, conditions, Set.of("pA", "pB")))
        .doesNotThrowAnyException();
  }

  @Test
  void validate_skipAndSleepInSameGroup_shouldPass() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.ParentOverrideCondition(
                "pA", MatchCondition.ConditionAction.SKIP, "expr", "g1"),
            new MatchCondition.SleepCondition("10m", "g1"));

    assertThatCode(() -> ConditionsValidator.validate(WF, STEP, conditions, Set.of("pA")))
        .doesNotThrowAnyException();
  }

  @Test
  void validate_sameGroupSkipAndCancel_shouldThrowConditionGroupInvalid() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.ParentOverrideCondition(
                "pA", MatchCondition.ConditionAction.SKIP, "exprA", "g1"),
            new MatchCondition.ParentOverrideCondition(
                "pB", MatchCondition.ConditionAction.CANCEL, "exprB", "g1"));

    assertThatThrownBy(() -> ConditionsValidator.validate(WF, STEP, conditions, Set.of("pA", "pB")))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("g1")
        .hasMessageContaining("SKIP")
        .hasMessageContaining("CANCEL")
        .hasMessageContaining(WF)
        .hasMessageContaining(STEP)
        .extracting(ex -> ((HatchetStateException) ex).getErrorCode())
        .isEqualTo(HatchetErrorCode.CONDITION_GROUP_INVALID);
  }

  @Test
  void validate_parentNotFound_shouldThrowConditionOrphaned() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.ParentOverrideCondition(
                "nonexistent", MatchCondition.ConditionAction.SKIP, "expr", "g1"));

    assertThatThrownBy(
            () -> ConditionsValidator.validate(WF, STEP, conditions, Set.of("knownParent")))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("nonexistent")
        .hasMessageContaining(WF)
        .hasMessageContaining(STEP)
        .extracting(ex -> ((HatchetStateException) ex).getErrorCode())
        .isEqualTo(HatchetErrorCode.CONDITION_ORPHANED);
  }

  @Test
  void validate_nullConditions_shouldThrowArgumentException() {
    assertThatThrownBy(() -> ConditionsValidator.validate(WF, STEP, null, Set.of()))
        .isInstanceOf(HatchetArgumentException.class);
  }

  @Test
  void validate_nullKnownReadableIds_shouldThrowArgumentException() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.ParentOverrideCondition(
                "pA", MatchCondition.ConditionAction.SKIP, "expr", ""));

    assertThatThrownBy(() -> ConditionsValidator.validate(WF, STEP, conditions, null))
        .isInstanceOf(HatchetArgumentException.class);
  }
}
