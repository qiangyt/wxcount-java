/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.hatchet.workflows.WorkflowsProto.CreateWorkflowStepOpts;
import com.hatchet.workflows.WorkflowsProto.CreateWorkflowVersionOpts;
import com.wxcount.hatchet.sdk.Backoff;
import com.wxcount.hatchet.sdk.RetryPolicy;
import com.wxcount.hatchet.sdk.StepPolicy;
import com.wxcount.hatchet.sdk.WorkflowPolicy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HatchetPolicyRetryTest {

  @Test
  void translateStep_customRetryAndBackoff_shouldPopulateRetriesAndBackoffFields() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(
            RetryPolicyClass.class.getAnnotation(RetryPolicy.class), null, null, null);
    StepPolicy step = new StepPolicy(null, null, null, null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);

    assertThat(builder.getRetries()).isEqualTo(5);
    assertThat(builder.getBackoffFactor()).isEqualTo(3.0f);
    assertThat(builder.getBackoffMaxSeconds()).isEqualTo(60);
  }

  @Test
  void translateStep_defaultRetry_shouldUseDefaults() {
    WorkflowPolicy workflow = new WorkflowPolicy(null, null, null, null);
    StepPolicy step = new StepPolicy(null, null, null, null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);

    assertThat(builder.getRetries()).isEqualTo(3);
    assertThat(builder.getBackoffFactor()).isEqualTo(2.0f);
    assertThat(builder.getBackoffMaxSeconds()).isEqualTo(30);
  }

  @Test
  void translateStep_stepLevelRetry_shouldOverrideWorkflowDefault() {
    WorkflowPolicy workflow = new WorkflowPolicy(null, null, null, null);
    StepPolicy step =
        new StepPolicy(RetryPolicyMethod.class.getAnnotation(RetryPolicy.class), null, null, null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);

    assertThat(builder.getRetries()).isEqualTo(7);
    assertThat(builder.getBackoffFactor()).isEqualTo(3.0f);
    assertThat(builder.getBackoffMaxSeconds()).isEqualTo(120);
  }

  @Test
  void translateWorkflow_withRetry_shouldNotTouchRetryFields() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(
            RetryPolicyClass.class.getAnnotation(RetryPolicy.class), null, null, null);

    CreateWorkflowVersionOpts.Builder builder = PolicyTranslator.translateWorkflow(workflow);

    assertThat(builder.getDefaultPriority()).isEqualTo(0);
    assertThat(builder.hasConcurrency()).isFalse();
  }

  @RetryPolicy(maxAttempts = 5, backoff = @Backoff(base = 2, factor = 3, max = 60))
  static final class RetryPolicyClass {}

  @RetryPolicy(maxAttempts = 7, backoff = @Backoff(base = 1, factor = 3, max = 120, jitter = false))
  static final class RetryPolicyMethod {}
}
