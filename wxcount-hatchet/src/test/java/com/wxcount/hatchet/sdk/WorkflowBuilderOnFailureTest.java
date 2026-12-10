/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowBuilderOnFailureTest {

  @Test
  void from_onFailureStepMatchingActionId_shouldSetOnFailureStep() {
    WorkflowDefinition def = WorkflowBuilder.from(OnFailureCleanupWorkflow.class);

    assertThat(def.onFailureStep()).isEqualTo("cleanup");
  }

  @Test
  void from_noOnFailureStep_shouldDefaultToEmpty() {
    WorkflowDefinition def = WorkflowBuilder.from(NoOnFailureWorkflow.class);

    assertThat(def.onFailureStep()).isEmpty();
  }

  @Test
  void from_onFailureStepNotFound_shouldThrowWithNotFoundMessage() {
    assertThatThrownBy(() -> WorkflowBuilder.from(OnFailureNonexistentWorkflow.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("onFailureStep 'nonexistent' not found");
  }

  @Test
  void from_onFailureStepMatchingReadableId_shouldSetOnFailureStep() {
    WorkflowDefinition def = WorkflowBuilder.from(OnFailureReadableIdWorkflow.class);

    assertThat(def.onFailureStep()).isEqualTo("cleanup-1");
  }

  @Workflow(name = "on-failure-cleanup", version = "v1", onFailureStep = "cleanup")
  static final class OnFailureCleanupWorkflow {

    @Step(actionId = "cleanup", order = 1)
    public void cleanup(StepContext ctx) {}
  }

  @Workflow(name = "no-on-failure", version = "v1")
  static final class NoOnFailureWorkflow {

    @Step(actionId = "step1", order = 1)
    public void step1(StepContext ctx) {}
  }

  @Workflow(name = "on-failure-nonexistent", version = "v1", onFailureStep = "nonexistent")
  static final class OnFailureNonexistentWorkflow {

    @Step(actionId = "step1", order = 1)
    public void step1(StepContext ctx) {}
  }

  @Workflow(name = "on-failure-readable-id", version = "v1", onFailureStep = "cleanup-1")
  static final class OnFailureReadableIdWorkflow {

    @Step(actionId = "wf:cleanup", order = 1, readableId = "cleanup-1")
    public void cleanup(StepContext ctx) {}
  }
}
