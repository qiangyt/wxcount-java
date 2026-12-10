/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.hatchet.v1.shared.condition.ConditionProto;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.MatchCondition;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConditionsTranslatorTest {

  @Test
  void translate_specAnchor_shouldSplitThreeWays() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.ParentOverrideCondition(
                "pA", MatchCondition.ConditionAction.SKIP, "output.ok == true", "g1"),
            new MatchCondition.SleepCondition("5m", "g2"),
            new MatchCondition.UserEventCondition("user:approve", "", "g2"));

    ConditionProto.TaskConditions result = ConditionsTranslator.translate(conditions);

    assertThat(result.getParentOverrideConditionsCount()).isEqualTo(1);
    ConditionProto.ParentOverrideMatchCondition parent = result.getParentOverrideConditions(0);
    assertThat(parent.getParentReadableId()).isEqualTo("pA");
    assertThat(parent.getBase().getReadableDataKey()).isEqualTo("pA:skip");
    assertThat(parent.getBase().getAction()).isEqualTo(ConditionProto.Action.SKIP);
    assertThat(parent.getBase().getOrGroupId()).isEqualTo(engineGroupId("g1"));
    assertThat(parent.getBase().getExpression()).isEqualTo("output.ok == true");

    assertThat(result.getSleepConditionsCount()).isEqualTo(1);
    ConditionProto.SleepMatchCondition sleep = result.getSleepConditions(0);
    assertThat(sleep.getSleepFor()).isEqualTo("5m");
    assertThat(sleep.getBase().getReadableDataKey()).isEqualTo("sleep:5m");
    assertThat(sleep.getBase().getAction()).isEqualTo(ConditionProto.Action.QUEUE);
    assertThat(sleep.getBase().getOrGroupId()).isEqualTo(engineGroupId("g2"));
    assertThat(sleep.getBase().getExpression()).isEmpty();

    assertThat(result.getUserEventConditionsCount()).isEqualTo(1);
    ConditionProto.UserEventMatchCondition event = result.getUserEventConditions(0);
    assertThat(event.getUserEventKey()).isEqualTo("user:approve");
    assertThat(event.getBase().getReadableDataKey()).isEqualTo("user:approve");
    assertThat(event.getBase().getAction()).isEqualTo(ConditionProto.Action.QUEUE);
    assertThat(event.getBase().getOrGroupId()).isEqualTo(engineGroupId("g2"));
    assertThat(event.getBase().getExpression()).isEmpty();
    assertThat(event.hasEventScope()).isFalse();
  }

  @Test
  void translate_sameOrGroup_shouldShareOrGroupIdAndActionQueue() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.UserEventCondition("evtA", "", "g1"),
            new MatchCondition.UserEventCondition("evtB", "", "g1"));

    ConditionProto.TaskConditions result = ConditionsTranslator.translate(conditions);

    assertThat(result.getUserEventConditionsCount()).isEqualTo(2);
    ConditionProto.UserEventMatchCondition e0 = result.getUserEventConditions(0);
    ConditionProto.UserEventMatchCondition e1 = result.getUserEventConditions(1);

    assertThat(e0.getBase().getOrGroupId()).isEqualTo(e1.getBase().getOrGroupId());
    assertThat(e0.getBase().getOrGroupId()).isEqualTo(engineGroupId("g1"));
    assertThat(UUID.fromString(e0.getBase().getOrGroupId())).isNotNull();
    assertThat(e0.getBase().getAction()).isEqualTo(ConditionProto.Action.QUEUE);
    assertThat(e1.getBase().getAction()).isEqualTo(ConditionProto.Action.QUEUE);
  }

  @Test
  void translate_groupActionInheritance_sleepInheritsSkipAction() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.ParentOverrideCondition(
                "pA", MatchCondition.ConditionAction.SKIP, "output.ok == true", "g1"),
            new MatchCondition.SleepCondition("10m", "g1"));

    ConditionProto.TaskConditions result = ConditionsTranslator.translate(conditions);

    assertThat(result.getParentOverrideConditionsCount()).isEqualTo(1);
    assertThat(result.getSleepConditionsCount()).isEqualTo(1);

    ConditionProto.ParentOverrideMatchCondition parent = result.getParentOverrideConditions(0);
    ConditionProto.SleepMatchCondition sleep = result.getSleepConditions(0);

    assertThat(parent.getBase().getOrGroupId()).isEqualTo(engineGroupId("g1"));
    assertThat(sleep.getBase().getOrGroupId()).isEqualTo(engineGroupId("g1"));
    assertThat(parent.getBase().getAction()).isEqualTo(ConditionProto.Action.SKIP);
    assertThat(sleep.getBase().getAction()).isEqualTo(ConditionProto.Action.SKIP);
  }

  @Test
  void translate_emptyOrGroupId_shouldAssignAutoGroupIds() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.UserEventCondition("evtA", "", ""),
            new MatchCondition.UserEventCondition("evtB", "", ""));

    ConditionProto.TaskConditions result = ConditionsTranslator.translate(conditions);

    assertThat(result.getUserEventConditionsCount()).isEqualTo(2);
    ConditionProto.UserEventMatchCondition e0 = result.getUserEventConditions(0);
    ConditionProto.UserEventMatchCondition e1 = result.getUserEventConditions(1);

    assertThat(e0.getBase().getOrGroupId()).isEqualTo(engineGroupId("__auto-1"));
    assertThat(e1.getBase().getOrGroupId()).isEqualTo(engineGroupId("__auto-2"));
    assertThat(e0.getBase().getOrGroupId()).isNotEqualTo(e1.getBase().getOrGroupId());
  }

  @Test
  void translate_autoGroupId_shouldSkipExplicitlyOccupiedValues() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.UserEventCondition("evtA", "", "__auto-1"),
            new MatchCondition.UserEventCondition("evtB", "", ""));

    ConditionProto.TaskConditions result = ConditionsTranslator.translate(conditions);

    assertThat(result.getUserEventConditionsCount()).isEqualTo(2);
    ConditionProto.UserEventMatchCondition e0 = result.getUserEventConditions(0);
    ConditionProto.UserEventMatchCondition e1 = result.getUserEventConditions(1);

    assertThat(e0.getBase().getOrGroupId()).isEqualTo(engineGroupId("__auto-1"));
    assertThat(e1.getBase().getOrGroupId()).isEqualTo(engineGroupId("__auto-2"));
  }

  @Test
  void translate_readableDataKey_shouldGenerateDefaultKeys() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.ParentOverrideCondition(
                "stepA", MatchCondition.ConditionAction.SKIP, "expr", "g1"),
            new MatchCondition.SleepCondition("10m", "g2"),
            new MatchCondition.UserEventCondition("user:approve", "", "g3"));

    ConditionProto.TaskConditions result = ConditionsTranslator.translate(conditions);

    assertThat(result.getParentOverrideConditions(0).getBase().getReadableDataKey())
        .isEqualTo("stepA:skip");
    assertThat(result.getSleepConditions(0).getBase().getReadableDataKey()).isEqualTo("sleep:10m");
    assertThat(result.getUserEventConditions(0).getBase().getReadableDataKey())
        .isEqualTo("user:approve");
  }

  @Test
  void translate_readableDataKeyConflict_shouldAppendDeterministicSuffix() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.SleepCondition("10m", "g1"),
            new MatchCondition.SleepCondition("10m", "g2"));

    ConditionProto.TaskConditions result = ConditionsTranslator.translate(conditions);

    assertThat(result.getSleepConditionsCount()).isEqualTo(2);
    assertThat(result.getSleepConditions(0).getBase().getReadableDataKey()).isEqualTo("sleep:10m");
    assertThat(result.getSleepConditions(1).getBase().getReadableDataKey())
        .isEqualTo("sleep:10m:2");
  }

  @Test
  void translate_readableDataKeyConflictTriple_shouldAppendSuffix3() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.SleepCondition("10m", "g1"),
            new MatchCondition.SleepCondition("10m", "g2"),
            new MatchCondition.SleepCondition("10m", "g3"));

    ConditionProto.TaskConditions result = ConditionsTranslator.translate(conditions);

    assertThat(result.getSleepConditions(0).getBase().getReadableDataKey()).isEqualTo("sleep:10m");
    assertThat(result.getSleepConditions(1).getBase().getReadableDataKey())
        .isEqualTo("sleep:10m:2");
    assertThat(result.getSleepConditions(2).getBase().getReadableDataKey())
        .isEqualTo("sleep:10m:3");
  }

  @Test
  void translate_emptyEventScope_shouldNotSet() {
    List<MatchCondition> conditions =
        List.of(new MatchCondition.UserEventCondition("evt", "", "g1"));

    ConditionProto.TaskConditions result = ConditionsTranslator.translate(conditions);

    assertThat(result.getUserEventConditions(0).hasEventScope()).isFalse();
  }

  @Test
  void translate_nonEmptyEventScope_shouldSet() {
    List<MatchCondition> conditions =
        List.of(new MatchCondition.UserEventCondition("evt", "scopeX", "g1"));

    ConditionProto.TaskConditions result = ConditionsTranslator.translate(conditions);

    assertThat(result.getUserEventConditions(0).hasEventScope()).isTrue();
    assertThat(result.getUserEventConditions(0).getEventScope()).isEqualTo("scopeX");
  }

  @Test
  void translate_emptyList_shouldReturnAllEmptyLists() {
    ConditionProto.TaskConditions result = ConditionsTranslator.translate(List.of());

    assertThat(result.getParentOverrideConditionsList()).isEmpty();
    assertThat(result.getSleepConditionsList()).isEmpty();
    assertThat(result.getUserEventConditionsList()).isEmpty();
  }

  @Test
  void translate_nullList_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ConditionsTranslator.translate(null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("conditions must not be null");
  }

  @Test
  void translate_listWithNullElement_shouldThrowHatchetArgumentException() {
    List<MatchCondition> conditions = new ArrayList<>();
    conditions.add(new MatchCondition.UserEventCondition("evt", "", "g1"));
    conditions.add(null);
    assertThatThrownBy(() -> ConditionsTranslator.translate(conditions))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("condition must not be null");
  }

  @Test
  void translate_singleParentOverride_shouldMatchLegacySkipIfSemantics() {
    List<MatchCondition> conditions =
        List.of(
            new MatchCondition.ParentOverrideCondition(
                "stepA", MatchCondition.ConditionAction.SKIP, "output.ok == true", ""));

    ConditionProto.TaskConditions result = ConditionsTranslator.translate(conditions);

    assertThat(result.getParentOverrideConditionsCount()).isEqualTo(1);
    ConditionProto.ParentOverrideMatchCondition parent = result.getParentOverrideConditions(0);
    assertThat(parent.getParentReadableId()).isEqualTo("stepA");
    assertThat(parent.getBase().getReadableDataKey()).isEqualTo("stepA:skip");
    assertThat(parent.getBase().getAction()).isEqualTo(ConditionProto.Action.SKIP);

    assertThat(parent.getBase().getOrGroupId())
        .isEqualTo(UUID.nameUUIDFromBytes("__auto-1".getBytes(StandardCharsets.UTF_8)).toString());
    assertThat(parent.getBase().getExpression()).isEqualTo("output.ok == true");
  }

  private static String engineGroupId(String logicalGroupId) {
    return UUID.nameUUIDFromBytes(logicalGroupId.getBytes(StandardCharsets.UTF_8)).toString();
  }
}
