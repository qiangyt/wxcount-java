/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowBuilderConditionsTest {

  @Test
  void from_singleStepMultiConditionsSameGroup_shouldParseCorrectly() {
    WorkflowDefinition def = WorkflowBuilder.from(MultiConditionSameGroupWorkflow.class);

    assertThat(def.steps()).hasSize(1);
    StepDefinition step = def.steps().get(0);
    assertThat(step.conditions()).hasSize(2);

    MatchCondition c0 = step.conditions().get(0);
    assertThat(c0).isInstanceOf(MatchCondition.SleepCondition.class);
    MatchCondition.SleepCondition sc = (MatchCondition.SleepCondition) c0;
    assertThat(sc.duration()).isEqualTo("10m");
    assertThat(sc.orGroupId()).isEqualTo("g1");

    MatchCondition c1 = step.conditions().get(1);
    assertThat(c1).isInstanceOf(MatchCondition.UserEventCondition.class);
    MatchCondition.UserEventCondition uc = (MatchCondition.UserEventCondition) c1;
    assertThat(uc.eventKey()).isEqualTo("user:approve");
    assertThat(uc.scope()).isEqualTo("");
    assertThat(uc.orGroupId()).isEqualTo("g1");
  }

  @Test
  void from_explicitCnfSkipIfAndUserEvent_shouldHaveSkipAction() {
    WorkflowDefinition def = WorkflowBuilder.from(ExplicitCnfWorkflow.class);

    assertThat(def.steps()).hasSize(2);
    StepDefinition step = def.steps().get(1);
    assertThat(step.conditions()).hasSize(2);

    MatchCondition c0 = step.conditions().get(0);
    assertThat(c0).isInstanceOf(MatchCondition.ParentOverrideCondition.class);
    MatchCondition.ParentOverrideCondition poc = (MatchCondition.ParentOverrideCondition) c0;
    assertThat(poc.action()).isEqualTo(MatchCondition.ConditionAction.SKIP);
    assertThat(poc.parent()).isEqualTo("root");
    assertThat(poc.expression()).isEqualTo("output.skip == true");
    assertThat(poc.orGroupId()).isEqualTo("g1");

    MatchCondition c1 = step.conditions().get(1);
    assertThat(c1).isInstanceOf(MatchCondition.UserEventCondition.class);
    MatchCondition.UserEventCondition uc = (MatchCondition.UserEventCondition) c1;
    assertThat(uc.eventKey()).isEqualTo("x");
    assertThat(uc.orGroupId()).isEqualTo("g1");
  }

  @Test
  void from_differentGroups_shouldPreserveGroupIds() {
    WorkflowDefinition def = WorkflowBuilder.from(DifferentGroupWorkflow.class);

    assertThat(def.steps()).hasSize(1);
    StepDefinition step = def.steps().get(0);
    assertThat(step.conditions()).hasSize(2);

    assertThat(step.conditions().get(0)).isInstanceOf(MatchCondition.SleepCondition.class);
    assertThat(((MatchCondition.SleepCondition) step.conditions().get(0)).orGroupId())
        .isEqualTo("g2");

    assertThat(step.conditions().get(1)).isInstanceOf(MatchCondition.UserEventCondition.class);
    assertThat(((MatchCondition.UserEventCondition) step.conditions().get(1)).orGroupId())
        .isEqualTo("g1");
  }

  @Test
  void from_repeatableAnnotations_shouldPreserveOrder() {
    WorkflowDefinition def = WorkflowBuilder.from(RepeatableSleepWorkflow.class);

    assertThat(def.steps()).hasSize(1);
    StepDefinition step = def.steps().get(0);
    assertThat(step.conditions()).hasSize(2);

    assertThat(step.conditions().get(0)).isInstanceOf(MatchCondition.SleepCondition.class);
    assertThat(((MatchCondition.SleepCondition) step.conditions().get(0)).duration())
        .isEqualTo("5m");

    assertThat(step.conditions().get(1)).isInstanceOf(MatchCondition.SleepCondition.class);
    assertThat(((MatchCondition.SleepCondition) step.conditions().get(1)).duration())
        .isEqualTo("10m");
  }

  @Test
  void from_noConditionAnnotations_shouldHaveEmptyConditions() {
    WorkflowDefinition def = WorkflowBuilder.from(NoConditionWorkflow.class);

    assertThat(def.steps()).hasSize(1);
    assertThat(def.steps().get(0).conditions()).isEmpty();
  }

  @Test
  void from_skipIfWithoutGroupId_shouldDefaultToEmptyGroup() {
    WorkflowDefinition def = WorkflowBuilder.from(SkipIfNoGroupWorkflow.class);

    assertThat(def.steps()).hasSize(2);
    StepDefinition downstream = def.steps().get(1);
    assertThat(downstream.conditions()).hasSize(1);

    MatchCondition c0 = downstream.conditions().get(0);
    assertThat(c0).isInstanceOf(MatchCondition.ParentOverrideCondition.class);
    MatchCondition.ParentOverrideCondition poc = (MatchCondition.ParentOverrideCondition) c0;
    assertThat(poc.orGroupId()).isEqualTo("");
  }

  @Test
  void from_durableTaskWithConditions_shouldParseConditions() {
    WorkflowDefinition def = WorkflowBuilder.from(DurableTaskConditionWorkflow.class);

    assertThat(def.steps()).hasSize(1);
    StepDefinition step = def.steps().get(0);
    assertThat(step.durable()).isTrue();
    assertThat(step.conditions()).hasSize(1);

    MatchCondition c0 = step.conditions().get(0);
    assertThat(c0).isInstanceOf(MatchCondition.SleepCondition.class);
    assertThat(((MatchCondition.SleepCondition) c0).duration()).isEqualTo("10m");
  }

  @Test
  void from_conditionOrder_shouldBeSkipIfThenSleepsThenEvents() {
    WorkflowDefinition def = WorkflowBuilder.from(ConditionOrderWorkflow.class);

    assertThat(def.steps()).hasSize(2);
    StepDefinition step = def.steps().get(1);
    assertThat(step.conditions()).hasSize(4);

    assertThat(step.conditions().get(0)).isInstanceOf(MatchCondition.ParentOverrideCondition.class);
    assertThat(step.conditions().get(1)).isInstanceOf(MatchCondition.SleepCondition.class);
    assertThat(step.conditions().get(2)).isInstanceOf(MatchCondition.SleepCondition.class);
    assertThat(step.conditions().get(3)).isInstanceOf(MatchCondition.UserEventCondition.class);
  }

  @Test
  void from_mixedActionsInSameGroup_shouldThrowConditionGroupInvalid() {
    assertThatThrownBy(() -> WorkflowBuilder.from(MixedActionWorkflow.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("g1")
        .hasMessageContaining("SKIP")
        .hasMessageContaining("CANCEL")
        .extracting(ex -> ((HatchetStateException) ex).getErrorCode())
        .isEqualTo(HatchetErrorCode.CONDITION_GROUP_INVALID);
  }

  @Test
  void from_orphanedParentCondition_shouldThrowConditionOrphaned() {
    assertThatThrownBy(() -> WorkflowBuilder.from(OrphanedParentWorkflow.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("nonexistent")
        .hasMessageContaining("orphan-wf")
        .extracting(ex -> ((HatchetStateException) ex).getErrorCode())
        .isEqualTo(HatchetErrorCode.CONDITION_ORPHANED);
  }

  @Workflow(name = "multi-cond-same-group", version = "v1")
  static final class MultiConditionSameGroupWorkflow {

    @DurableTask(actionId = "wf:multi-cond")
    @SleepCondition(duration = "10m", orGroupId = "g1")
    @UserEventCondition(eventKey = "user:approve", orGroupId = "g1")
    public Object multiCond(DurableContext ctx) {
      return null;
    }
  }

  @Workflow(name = "explicit-cnf", version = "v1")
  static final class ExplicitCnfWorkflow {

    @Step(actionId = "wf:root", order = 1, readableId = "root")
    public void root(StepContext ctx) {}

    @Step(
        actionId = "wf:downstream",
        order = 2,
        parents = {"root"},
        readableId = "downstream")
    @SkipIf(parent = "root", expr = "output.skip == true", orGroupId = "g1")
    @UserEventCondition(eventKey = "x", orGroupId = "g1")
    public void downstream(StepContext ctx) {}
  }

  @Workflow(name = "different-group", version = "v1")
  static final class DifferentGroupWorkflow {

    @DurableTask(actionId = "wf:diff-group")
    @UserEventCondition(eventKey = "a", orGroupId = "g1")
    @SleepCondition(duration = "5m", orGroupId = "g2")
    public Object diffGroup(DurableContext ctx) {
      return null;
    }
  }

  @Workflow(name = "mixed-action", version = "v1")
  static final class MixedActionWorkflow {

    @Step(actionId = "wf:pA", order = 1, readableId = "pA")
    public void pA(StepContext ctx) {}

    @Step(actionId = "wf:pB", order = 2, readableId = "pB")
    public void pB(StepContext ctx) {}

    @Step(
        actionId = "wf:downstream",
        order = 3,
        parents = {"pA", "pB"},
        readableId = "downstream")
    @SkipIf(parent = "pA", expr = "output.x == true", orGroupId = "g1")
    @CancelIf(parent = "pB", expr = "output.y == true", orGroupId = "g1")
    public void downstream(StepContext ctx) {}
  }

  @Workflow(name = "orphan-wf", version = "v1")
  static final class OrphanedParentWorkflow {

    @Step(actionId = "wf:root", order = 1, readableId = "root")
    public void root(StepContext ctx) {}

    @Step(
        actionId = "wf:downstream",
        order = 2,
        parents = {"root"},
        readableId = "downstream")
    @SkipIf(parent = "nonexistent", expr = "output.x == true")
    public void downstream(StepContext ctx) {}
  }

  @Workflow(name = "repeatable-sleep", version = "v1")
  static final class RepeatableSleepWorkflow {

    @DurableTask(actionId = "wf:repeatable")
    @SleepCondition(duration = "5m")
    @SleepCondition(duration = "10m")
    public Object repeatable(DurableContext ctx) {
      return null;
    }
  }

  @Workflow(name = "no-condition", version = "v1")
  static final class NoConditionWorkflow {

    @Step(actionId = "wf:plain", order = 1)
    public void plain(StepContext ctx) {}
  }

  @Workflow(name = "skip-no-group", version = "v1")
  static final class SkipIfNoGroupWorkflow {

    @Step(actionId = "wf:root", order = 1, readableId = "root")
    public void root(StepContext ctx) {}

    @Step(
        actionId = "wf:downstream",
        order = 2,
        parents = {"root"},
        readableId = "downstream")
    @SkipIf(parent = "root", expr = "output.skip == true")
    public void downstream(StepContext ctx) {}
  }

  @Workflow(name = "durable-condition", version = "v1")
  static final class DurableTaskConditionWorkflow {

    @DurableTask(actionId = "wf:durable-cond")
    @SleepCondition(duration = "10m")
    public Object durableCond(DurableContext ctx) {
      return null;
    }
  }

  @Workflow(name = "condition-order", version = "v1")
  static final class ConditionOrderWorkflow {

    @Step(actionId = "wf:root", order = 1, readableId = "root")
    public void root(StepContext ctx) {}

    @Step(
        actionId = "wf:downstream",
        order = 2,
        parents = {"root"},
        readableId = "downstream")
    @SkipIf(parent = "root", expr = "output.x == true")
    @SleepCondition(duration = "5m")
    @SleepCondition(duration = "10m")
    @UserEventCondition(eventKey = "ev")
    public void downstream(StepContext ctx) {}
  }
}
