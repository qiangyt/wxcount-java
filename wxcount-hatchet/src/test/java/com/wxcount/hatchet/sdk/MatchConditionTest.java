/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MatchConditionTest {

  @Test
  void parentOverrideCondition_shouldHoldFields() {
    MatchCondition condition =
        new MatchCondition.ParentOverrideCondition(
            "parentStep", MatchCondition.ConditionAction.SKIP, "expr", "groupA");

    assertThat(condition).isInstanceOf(MatchCondition.ParentOverrideCondition.class);
    MatchCondition.ParentOverrideCondition po = (MatchCondition.ParentOverrideCondition) condition;
    assertThat(po.parent()).isEqualTo("parentStep");
    assertThat(po.action()).isEqualTo(MatchCondition.ConditionAction.SKIP);
    assertThat(po.expression()).isEqualTo("expr");
    assertThat(po.orGroupId()).isEqualTo("groupA");
  }

  @Test
  void sleepCondition_shouldHoldFields() {
    MatchCondition condition = new MatchCondition.SleepCondition("10m", "groupB");

    assertThat(condition).isInstanceOf(MatchCondition.SleepCondition.class);
    MatchCondition.SleepCondition sc = (MatchCondition.SleepCondition) condition;
    assertThat(sc.duration()).isEqualTo("10m");
    assertThat(sc.orGroupId()).isEqualTo("groupB");
  }

  @Test
  void userEventCondition_shouldHoldFields() {
    MatchCondition condition = new MatchCondition.UserEventCondition("evt", "scopeX", "groupC");

    assertThat(condition).isInstanceOf(MatchCondition.UserEventCondition.class);
    MatchCondition.UserEventCondition uc = (MatchCondition.UserEventCondition) condition;
    assertThat(uc.eventKey()).isEqualTo("evt");
    assertThat(uc.scope()).isEqualTo("scopeX");
    assertThat(uc.orGroupId()).isEqualTo("groupC");
  }

  @Test
  void sealedExhaustivePatternMatching_shouldCoverAllSubtypes() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.ParentOverrideCondition(
                "p", MatchCondition.ConditionAction.CANCEL, "e", "g1"),
            new MatchCondition.SleepCondition("5m", "g2"),
            new MatchCondition.UserEventCondition("k", "s", "g3"));

    int[] counts = {0, 0, 0};
    for (MatchCondition c : conditions) {
      switch (c) {
        case MatchCondition.ParentOverrideCondition po -> counts[0]++;
        case MatchCondition.SleepCondition sc -> counts[1]++;
        case MatchCondition.UserEventCondition uc -> counts[2]++;
      }
    }

    assertThat(counts).containsExactly(1, 1, 1);
  }

  @Test
  void parentOverrideCondition_nullParent_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(
            () ->
                new MatchCondition.ParentOverrideCondition(
                    null, MatchCondition.ConditionAction.SKIP, "expr", "group"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("parent");
  }

  @Test
  void parentOverrideCondition_blankParent_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(
            () ->
                new MatchCondition.ParentOverrideCondition(
                    "  ", MatchCondition.ConditionAction.SKIP, "expr", "group"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("parent");
  }

  @Test
  void parentOverrideCondition_nullAction_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(
            () -> new MatchCondition.ParentOverrideCondition("parent", null, "expr", "group"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("action");
  }

  @Test
  void parentOverrideCondition_nullExpression_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(
            () ->
                new MatchCondition.ParentOverrideCondition(
                    "parent", MatchCondition.ConditionAction.SKIP, null, "group"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("expression");
  }

  @Test
  void parentOverrideCondition_blankExpression_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(
            () ->
                new MatchCondition.ParentOverrideCondition(
                    "parent", MatchCondition.ConditionAction.SKIP, "  ", "group"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("expression");
  }

  @Test
  void sleepCondition_nullDuration_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> new MatchCondition.SleepCondition(null, "group"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("duration");
  }

  @Test
  void sleepCondition_blankDuration_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> new MatchCondition.SleepCondition("  ", "group"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("duration");
  }

  @Test
  void userEventCondition_nullEventKey_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> new MatchCondition.UserEventCondition(null, "scope", "group"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("eventKey");
  }

  @Test
  void userEventCondition_blankEventKey_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> new MatchCondition.UserEventCondition("  ", "scope", "group"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("eventKey");
  }

  @Test
  void parentOverrideCondition_nullOrGroupId_shouldNormalizeToEmptyString() {
    MatchCondition.ParentOverrideCondition po =
        new MatchCondition.ParentOverrideCondition(
            "parent", MatchCondition.ConditionAction.SKIP, "expr", null);

    assertThat(po.orGroupId()).isEmpty();
  }

  @Test
  void sleepCondition_nullOrGroupId_shouldNormalizeToEmptyString() {
    MatchCondition.SleepCondition sc = new MatchCondition.SleepCondition("10m", null);

    assertThat(sc.orGroupId()).isEmpty();
  }

  @Test
  void userEventCondition_nullOrGroupId_shouldNormalizeToEmptyString() {
    MatchCondition.UserEventCondition uc =
        new MatchCondition.UserEventCondition("evt", "scope", null);

    assertThat(uc.orGroupId()).isEmpty();
  }

  @Test
  void userEventCondition_nullScope_shouldNormalizeToEmptyString() {
    MatchCondition.UserEventCondition uc =
        new MatchCondition.UserEventCondition("evt", null, "group");

    assertThat(uc.scope()).isEmpty();
  }

}
