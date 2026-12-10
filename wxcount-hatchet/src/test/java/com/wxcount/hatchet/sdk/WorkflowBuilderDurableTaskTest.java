/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowBuilderDurableTaskTest {

  @Test
  void from_pureDurableTask_shouldMarkDurableAndKindDurable() {
    WorkflowDefinition def = WorkflowBuilder.from(PureDurableWorkflow.class);

    assertThat(def.steps()).hasSize(1);
    assertThat(def.steps().get(0).durable()).isTrue();
    assertThat(def.steps().get(0).actionId()).isEqualTo("wf:sleep");
    assertThat(def.kind()).isEqualTo("DURABLE");
  }

  @Test
  void from_mixedStepAndDurableTask_shouldContainBothAndKindDurable() {
    WorkflowDefinition def = WorkflowBuilder.from(MixedStepDurableWorkflow.class);

    assertThat(def.steps()).hasSize(2);

    StepDefinition parseStep =
        def.steps().stream().filter(s -> "wf:parse".equals(s.actionId())).findFirst().orElseThrow();
    StepDefinition sleepStep =
        def.steps().stream().filter(s -> "wf:sleep".equals(s.actionId())).findFirst().orElseThrow();
    assertThat(parseStep.durable()).isFalse();
    assertThat(sleepStep.durable()).isTrue();
    assertThat(def.kind()).isEqualTo("DURABLE");
  }

  @Test
  void from_dagStepsWithDurableTask_shouldOverrideKindToDurable() {
    WorkflowDefinition def = WorkflowBuilder.from(DagWithDurableWorkflow.class);

    assertThat(def.steps()).hasSize(3);
    assertThat(def.kind()).isEqualTo("DURABLE");
  }

  @Test
  void from_durableTaskWithMissingParent_shouldThrowParentOutputMissing() {
    assertThatThrownBy(() -> WorkflowBuilder.from(DurableMissingParentWorkflow.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("parent step")
        .hasMessageContaining("nonexistent")
        .hasMessageContaining("not found");
  }

  @Test
  void from_durableTaskInCycle_shouldThrowCycleDetected() {
    assertThatThrownBy(() -> WorkflowBuilder.from(DurableCycleWorkflow.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("cycle")
        .hasMessageContaining("A")
        .hasMessageContaining("B");
  }

  @Test
  void from_durableTaskWithoutReadableId_shouldFallbackToActionId() {
    WorkflowDefinition def = WorkflowBuilder.from(DurableFallbackReadableIdWorkflow.class);

    assertThat(def.steps()).hasSize(2);

    StepDefinition sleepStep =
        def.steps().stream().filter(s -> "wf:sleep".equals(s.actionId())).findFirst().orElseThrow();
    assertThat(sleepStep.readableId()).isEqualTo("wf:sleep");

    StepDefinition nextStep =
        def.steps().stream().filter(s -> "wf:next".equals(s.actionId())).findFirst().orElseThrow();
    assertThat(nextStep.parents()).containsExactly("wf:sleep");
  }

  @Test
  void from_onFailureStepReferencingDurableStep_shouldMatch() {
    WorkflowDefinition def = WorkflowBuilder.from(OnFailureDurableWorkflow.class);

    assertThat(def.onFailureStep()).isEqualTo("cleanup-durable");
  }

  @Workflow(name = "pure-durable", version = "v1")
  static final class PureDurableWorkflow {

    @DurableTask(actionId = "wf:sleep")
    public void sleep(DurableContext ctx) {}
  }

  @Workflow(name = "mixed-step-durable", version = "v1")
  static final class MixedStepDurableWorkflow {

    @Step(actionId = "wf:parse", order = 1)
    public void parse(StepContext ctx) {}

    @DurableTask(actionId = "wf:sleep")
    public void sleep(DurableContext ctx) {}
  }

  @Workflow(name = "dag-with-durable", version = "v1")
  static final class DagWithDurableWorkflow {

    @Step(actionId = "wf:root", order = 1, readableId = "root")
    public void root(StepContext ctx) {}

    @Step(
        actionId = "wf:A",
        order = 2,
        parents = {"root"},
        readableId = "A")
    public void stepA(StepContext ctx) {}

    @DurableTask(actionId = "wf:sleep")
    public void sleep(DurableContext ctx) {}
  }

  @Workflow(name = "durable-missing-parent", version = "v1")
  static final class DurableMissingParentWorkflow {

    @DurableTask(
        actionId = "wf:sleep",
        parents = {"nonexistent"})
    public void sleep(DurableContext ctx) {}
  }

  @Workflow(name = "durable-cycle", version = "v1")
  static final class DurableCycleWorkflow {

    @DurableTask(
        actionId = "wf:A",
        parents = {"B"},
        readableId = "A")
    public void stepA(DurableContext ctx) {}

    @Step(
        actionId = "wf:B",
        order = 1,
        parents = {"A"},
        readableId = "B")
    public void stepB(StepContext ctx) {}
  }

  @Workflow(name = "durable-fallback", version = "v1")
  static final class DurableFallbackReadableIdWorkflow {

    @DurableTask(actionId = "wf:sleep")
    public void sleep(DurableContext ctx) {}

    @Step(
        actionId = "wf:next",
        order = 1,
        parents = {"wf:sleep"})
    public void next(StepContext ctx) {}
  }

  @Workflow(name = "on-failure-durable", version = "v1", onFailureStep = "cleanup-durable")
  static final class OnFailureDurableWorkflow {

    @DurableTask(actionId = "wf:cleanup", readableId = "cleanup-durable")
    public void cleanup(DurableContext ctx) {}
  }
}
