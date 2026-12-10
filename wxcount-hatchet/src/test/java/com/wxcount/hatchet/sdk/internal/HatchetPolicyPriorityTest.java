/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.hatchet.workflows.WorkflowsProto.CreateWorkflowVersionOpts;
import com.wxcount.hatchet.sdk.Priority;
import com.wxcount.hatchet.sdk.WorkflowPolicy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HatchetPolicyPriorityTest {

  @Test
  void translateWorkflow_customPriority_shouldPopulateDefaultPriority() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(null, null, PriorityClass.class.getAnnotation(Priority.class), null);

    CreateWorkflowVersionOpts.Builder builder = PolicyTranslator.translateWorkflow(workflow);

    assertThat(builder.getDefaultPriority()).isEqualTo(7);
  }

  @Test
  void translateWorkflow_defaultPriority_shouldBeZero() {
    WorkflowPolicy workflow = new WorkflowPolicy(null, null, null, null);

    CreateWorkflowVersionOpts.Builder builder = PolicyTranslator.translateWorkflow(workflow);

    assertThat(builder.getDefaultPriority()).isEqualTo(0);
  }

  @Test
  void translateWorkflow_negativePriority_shouldPassThrough() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(null, null, PriorityNegative.class.getAnnotation(Priority.class), null);

    CreateWorkflowVersionOpts.Builder builder = PolicyTranslator.translateWorkflow(workflow);

    assertThat(builder.getDefaultPriority()).isEqualTo(-1);
  }

  @Test
  void translateWorkflow_priorityOnly_shouldNotSetConcurrency() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(null, null, PriorityClass.class.getAnnotation(Priority.class), null);

    CreateWorkflowVersionOpts.Builder builder = PolicyTranslator.translateWorkflow(workflow);

    assertThat(builder.hasConcurrency()).isFalse();
  }

  @Priority(value = 7)
  static final class PriorityClass {}

  @Priority(value = -1)
  static final class PriorityNegative {}
}
