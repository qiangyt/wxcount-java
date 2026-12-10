/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowBuilderTest {

  @Test
  void from_workflowWithTwoSteps_shouldExtractNameVersionAndSteps() {
    WorkflowDefinition def = WorkflowBuilder.from(SampleWorkflow.class);

    assertThat(def.name()).isEqualTo("sample");
    assertThat(def.version()).isEqualTo("v1");
    assertThat(def.steps()).hasSize(2);
    assertThat(def.steps().get(0).actionId()).isEqualTo("sample:parse");
    assertThat(def.steps().get(0).order()).isEqualTo(1);
    assertThat(def.steps().get(1).actionId()).isEqualTo("sample:embed");
    assertThat(def.steps().get(1).order()).isEqualTo(2);
  }

  @Test
  void from_workflowDefinition_shouldHaveNoProtoReferences() {
    WorkflowDefinition def = WorkflowBuilder.from(SampleWorkflow.class);

    assertThat(def.name()).isInstanceOf(String.class);
    assertThat(def.version()).isInstanceOf(String.class);
    def.steps()
        .forEach(
            step -> {
              assertThat(step.actionId()).isInstanceOf(String.class);
              assertThat(step.order()).isInstanceOf(Integer.class);
            });
  }

  @Test
  void from_classWithoutWorkflowAnnotation_shouldThrow() {
    assertThatThrownBy(() -> WorkflowBuilder.from(NoAnnotationClass.class))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("@Workflow");
  }

  @Test
  void from_workflowWithoutSteps_shouldReturnEmptyStepList() {
    WorkflowDefinition def = WorkflowBuilder.from(EmptyWorkflow.class);
    assertThat(def.steps()).isEmpty();
  }

  @Test
  void from_sameOrderMixed_shouldSortByActionId() {
    WorkflowDefinition def = WorkflowBuilder.from(SameOrderWorkflow.class);

    assertThat(def.steps()).hasSize(3);

    assertThat(def.steps().get(0).actionId()).isEqualTo("same:aaa");
    assertThat(def.steps().get(1).actionId()).isEqualTo("same:bbb");
    assertThat(def.steps().get(2).actionId()).isEqualTo("same:durable");
  }

  @Workflow(name = "same-order", version = "v1")
  static final class SameOrderWorkflow {

    @Step(actionId = "same:bbb", order = 1)
    public void stepB(StepContext ctx) {}

    @Step(actionId = "same:aaa", order = 1)
    public void stepA(StepContext ctx) {}

    @DurableTask(actionId = "same:durable")
    public void durableStep(DurableContext ctx) {}
  }

  @Workflow(name = "sample", version = "v1")
  static final class SampleWorkflow {

    @Step(actionId = "sample:parse", order = 1)
    public void parse(StepContext ctx) {}

    @Step(actionId = "sample:embed", order = 2)
    public void embed(StepContext ctx) {}
  }

  @Workflow(name = "empty", version = "v1")
  static final class EmptyWorkflow {}

  static final class NoAnnotationClass {}

  @SuppressWarnings("unused")
  private static void touchList(List<?> list) {
    if (list == null) {
      throw new IllegalArgumentException();
    }
  }
}
