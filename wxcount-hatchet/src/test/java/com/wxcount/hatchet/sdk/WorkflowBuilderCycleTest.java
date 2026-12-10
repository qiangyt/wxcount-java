/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowBuilderCycleTest {

  @Test
  void from_dagWithSharedRoot_shouldReturnDefinitionWithoutException() {
    assertThatCode(() -> WorkflowBuilder.from(SharedRootDagWorkflow.class))
        .doesNotThrowAnyException();

    WorkflowDefinition def = WorkflowBuilder.from(SharedRootDagWorkflow.class);
    assertThat(def.steps()).hasSize(3);
  }

  @Test
  void from_chainDag_shouldReturnDefinitionWithoutException() {
    assertThatCode(() -> WorkflowBuilder.from(ChainDagWorkflow.class)).doesNotThrowAnyException();

    WorkflowDefinition def = WorkflowBuilder.from(ChainDagWorkflow.class);
    assertThat(def.steps()).hasSize(3);
  }

  @Test
  void from_readableIdFallbackToActionId_shouldResolveParentReference() {
    assertThatCode(() -> WorkflowBuilder.from(ReadableIdFallbackWorkflow.class))
        .doesNotThrowAnyException();

    WorkflowDefinition def = WorkflowBuilder.from(ReadableIdFallbackWorkflow.class);
    assertThat(def.steps()).hasSize(2);
  }

  @Test
  void from_simpleTwoNodeCycle_shouldThrowCycleDetected() {
    assertThatThrownBy(() -> WorkflowBuilder.from(SimpleCycleWorkflow.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("cycle")
        .hasMessageContaining("A")
        .hasMessageContaining("B");
  }

  @Test
  void from_fourNodeCycle_shouldThrowCycleDetected() {
    assertThatThrownBy(() -> WorkflowBuilder.from(FourNodeCycleWorkflow.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("cycle")
        .hasMessageContaining("A")
        .hasMessageContaining("B")
        .hasMessageContaining("C")
        .hasMessageContaining("D");
  }

  @Test
  void from_parentReferenceNotFound_shouldThrowWithNotFoundMessage() {
    assertThatThrownBy(() -> WorkflowBuilder.from(ParentNotFoundWorkflow.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("parent step")
        .hasMessageContaining("nonexistent")
        .hasMessageContaining("not found");
  }

  @Workflow(name = "shared-root-dag", version = "v1")
  static final class SharedRootDagWorkflow {

    @Step(actionId = "wf:root", order = 1, readableId = "root")
    public void root(StepContext ctx) {}

    @Step(
        actionId = "wf:A",
        order = 2,
        parents = {"root"},
        readableId = "A")
    public void stepA(StepContext ctx) {}

    @Step(
        actionId = "wf:B",
        order = 3,
        parents = {"root"},
        readableId = "B")
    public void stepB(StepContext ctx) {}
  }

  @Workflow(name = "chain-dag", version = "v1")
  static final class ChainDagWorkflow {

    @Step(actionId = "wf:A", order = 1, readableId = "A")
    public void stepA(StepContext ctx) {}

    @Step(
        actionId = "wf:B",
        order = 2,
        parents = {"A"},
        readableId = "B")
    public void stepB(StepContext ctx) {}

    @Step(
        actionId = "wf:C",
        order = 3,
        parents = {"B"},
        readableId = "C")
    public void stepC(StepContext ctx) {}
  }

  @Workflow(name = "readable-id-fallback", version = "v1")
  static final class ReadableIdFallbackWorkflow {

    @Step(actionId = "wf:root", order = 1)
    public void root(StepContext ctx) {}

    @Step(
        actionId = "wf:B",
        order = 2,
        parents = {"wf:root"},
        readableId = "B")
    public void stepB(StepContext ctx) {}
  }

  @Workflow(name = "simple-cycle", version = "v1")
  static final class SimpleCycleWorkflow {

    @Step(
        actionId = "wf:A",
        order = 1,
        parents = {"B"},
        readableId = "A")
    public void stepA(StepContext ctx) {}

    @Step(
        actionId = "wf:B",
        order = 2,
        parents = {"A"},
        readableId = "B")
    public void stepB(StepContext ctx) {}
  }

  @Workflow(name = "four-node-cycle", version = "v1")
  static final class FourNodeCycleWorkflow {

    @Step(
        actionId = "wf:A",
        order = 1,
        parents = {"D"},
        readableId = "A")
    public void stepA(StepContext ctx) {}

    @Step(
        actionId = "wf:B",
        order = 2,
        parents = {"A"},
        readableId = "B")
    public void stepB(StepContext ctx) {}

    @Step(
        actionId = "wf:C",
        order = 3,
        parents = {"B"},
        readableId = "C")
    public void stepC(StepContext ctx) {}

    @Step(
        actionId = "wf:D",
        order = 4,
        parents = {"C"},
        readableId = "D")
    public void stepD(StepContext ctx) {}
  }

  @Workflow(name = "parent-not-found", version = "v1")
  static final class ParentNotFoundWorkflow {

    @Step(
        actionId = "wf:X",
        order = 1,
        parents = {"nonexistent"},
        readableId = "X")
    public void stepX(StepContext ctx) {}
  }
}
