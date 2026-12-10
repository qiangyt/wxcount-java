/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.hatchet.workflows.WorkflowsProto.CreateWorkflowStepOpts;
import com.hatchet.workflows.WorkflowsProto.CreateWorkflowVersionOpts;
import com.wxcount.hatchet.sdk.Concurrency;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.Priority;
import com.wxcount.hatchet.sdk.RetryPolicy;
import com.wxcount.hatchet.sdk.StepPolicy;
import com.wxcount.hatchet.sdk.Timeout;
import com.wxcount.hatchet.sdk.WorkflowPolicy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HatchetPolicyOverlayTest {

  @Test
  void translateStep_stepAllNull_shouldFallbackToWorkflowDefaults() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(
            WorkflowLevelRetry.class.getAnnotation(RetryPolicy.class),
            WorkflowLevelTimeout.class.getAnnotation(Timeout.class),
            null,
            null);
    StepPolicy step = new StepPolicy(null, null, null, null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);

    assertThat(builder.getRetries()).isEqualTo(2);
    assertThat(builder.getTimeout()).isEqualTo("10m");
  }

  @Test
  void translateStep_stepOverrides_shouldReplaceWorkflowDefaults() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(
            WorkflowLevelRetry.class.getAnnotation(RetryPolicy.class),
            WorkflowLevelTimeout.class.getAnnotation(Timeout.class),
            null,
            null);
    StepPolicy step =
        new StepPolicy(
            StepLevelRetry.class.getAnnotation(RetryPolicy.class),
            StepLevelTimeout.class.getAnnotation(Timeout.class),
            null,
            null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);

    assertThat(builder.getRetries()).isEqualTo(8);
    assertThat(builder.getTimeout()).isEqualTo("2h");
  }

  @Test
  void translateStep_partialOverride_shouldMixStepAndWorkflowValues() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(
            WorkflowLevelRetry.class.getAnnotation(RetryPolicy.class),
            WorkflowLevelTimeout.class.getAnnotation(Timeout.class),
            null,
            null);
    StepPolicy step =
        new StepPolicy(StepLevelRetry.class.getAnnotation(RetryPolicy.class), null, null, null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);

    assertThat(builder.getRetries()).isEqualTo(8);
    assertThat(builder.getTimeout()).isEqualTo("10m");
  }

  @Test
  void translateStep_nullStep_shouldTreatAsAllNull() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(
            WorkflowLevelRetry.class.getAnnotation(RetryPolicy.class),
            WorkflowLevelTimeout.class.getAnnotation(Timeout.class),
            null,
            null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(null, workflow);

    assertThat(builder.getRetries()).isEqualTo(2);
    assertThat(builder.getTimeout()).isEqualTo("10m");
  }

  @Test
  void translateStep_nullWorkflow_shouldThrow() {
    try {
      PolicyTranslator.translateStep(new StepPolicy(null, null, null, null), null);
      throw new AssertionError("Expected HatchetArgumentException");
    } catch (HatchetArgumentException e) {
      assertThat(e.getMessage()).contains("workflow policy");
    }
  }

  @Test
  void translateWorkflow_allAnnotations_shouldPopulateAllFields() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(
            WorkflowLevelRetry.class.getAnnotation(RetryPolicy.class),
            WorkflowLevelTimeout.class.getAnnotation(Timeout.class),
            WorkflowLevelPriority.class.getAnnotation(Priority.class),
            WorkflowLevelConcurrency.class.getAnnotation(Concurrency.class));

    CreateWorkflowVersionOpts.Builder builder = PolicyTranslator.translateWorkflow(workflow);

    assertThat(builder.getDefaultPriority()).isEqualTo(9);
    assertThat(builder.hasConcurrency()).isTrue();
    assertThat(builder.getConcurrency().getMaxRuns()).isEqualTo(2);
    assertThat(builder.getConcurrency().getExpression()).isEqualTo("input.tenantCode");
  }

  @Test
  void translateWorkflow_nullPolicy_shouldThrow() {
    try {
      PolicyTranslator.translateWorkflow(null);
      throw new AssertionError("Expected HatchetArgumentException");
    } catch (HatchetArgumentException e) {
      assertThat(e.getMessage()).contains("policy");
    }
  }

  @RetryPolicy(maxAttempts = 2)
  @Timeout(duration = "10m")
  static final class WorkflowLevelRetry {}

  @Timeout(duration = "10m")
  static final class WorkflowLevelTimeout {}

  @Priority(value = 9)
  static final class WorkflowLevelPriority {}

  @Concurrency(maxRuns = 2, key = "${input.tenantCode}")
  static final class WorkflowLevelConcurrency {}

  @RetryPolicy(maxAttempts = 8)
  static final class StepLevelRetry {}

  @Timeout(duration = "2h")
  static final class StepLevelTimeout {}
}
