/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WorkflowBuilderKindTest {

  @Test
  void from_multiStepNoParents_shouldReturnDag() {
    WorkflowDefinition def = WorkflowBuilder.from(MultiStepNoParentsWorkflow.class);

    assertThat(def.steps()).hasSize(3);
    assertThat(def.kind()).isEqualTo("DAG");
  }

  @Test
  void from_singleStepNoParents_shouldReturnFunction() {
    WorkflowDefinition def = WorkflowBuilder.from(SingleStepNoParentsWorkflow.class);

    assertThat(def.steps()).hasSize(1);
    assertThat(def.kind()).isEqualTo("FUNCTION");
  }

  @Test
  void from_singleStepWithParents_shouldReturnDag() {

    WorkflowDefinition def = WorkflowBuilder.from(SingleStepWithParentsWorkflow.class);

    assertThat(def.steps()).hasSize(2);
    assertThat(def.steps().get(1).parents()).isNotEmpty();
    assertThat(def.kind()).isEqualTo("DAG");
  }

  @Test
  void from_multiStepWithParents_shouldReturnDag() {
    WorkflowDefinition def = WorkflowBuilder.from(MultiStepWithParentsWorkflow.class);

    assertThat(def.steps()).hasSize(2);
    assertThat(def.kind()).isEqualTo("DAG");
  }

  @Workflow(name = "multi-step-no-parents", version = "v1")
  static final class MultiStepNoParentsWorkflow {

    @Step(actionId = "wf:A", order = 1, readableId = "A")
    public void stepA(StepContext ctx) {}

    @Step(actionId = "wf:B", order = 2, readableId = "B")
    public void stepB(StepContext ctx) {}

    @Step(actionId = "wf:C", order = 3, readableId = "C")
    public void stepC(StepContext ctx) {}
  }

  @Workflow(name = "single-step-no-parents", version = "v1")
  static final class SingleStepNoParentsWorkflow {

    @Step(actionId = "wf:single", order = 1, readableId = "single")
    public void stepSingle(StepContext ctx) {}
  }

  @Workflow(name = "single-step-with-parents", version = "v1")
  static final class SingleStepWithParentsWorkflow {

    @Step(actionId = "wf:root", order = 1, readableId = "root")
    public void root(StepContext ctx) {}

    @Step(
        actionId = "wf:single",
        order = 2,
        parents = {"root"},
        readableId = "single")
    public void stepSingle(StepContext ctx) {}
  }

  @Workflow(name = "multi-step-with-parents", version = "v1")
  static final class MultiStepWithParentsWorkflow {

    @Step(actionId = "wf:root", order = 1, readableId = "root")
    public void root(StepContext ctx) {}

    @Step(
        actionId = "wf:A",
        order = 2,
        parents = {"root"},
        readableId = "A")
    public void stepA(StepContext ctx) {}
  }
}
