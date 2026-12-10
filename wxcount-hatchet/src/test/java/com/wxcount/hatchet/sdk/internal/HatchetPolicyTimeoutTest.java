/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.hatchet.workflows.WorkflowsProto.CreateWorkflowStepOpts;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.StepPolicy;
import com.wxcount.hatchet.sdk.Timeout;
import com.wxcount.hatchet.sdk.WorkflowPolicy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HatchetPolicyTimeoutTest {

  @Test
  void translateStep_goDuration_shouldPassThroughAsString() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(null, TimeoutClass.class.getAnnotation(Timeout.class), null, null);
    StepPolicy step = new StepPolicy(null, null, null, null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);

    assertThat(builder.getTimeout()).isEqualTo("5m");
  }

  @Test
  void translateStep_defaultTimeout_shouldBeThirtySeconds() {
    WorkflowPolicy workflow = new WorkflowPolicy(null, null, null, null);
    StepPolicy step = new StepPolicy(null, null, null, null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);

    assertThat(builder.getTimeout()).isEqualTo("30s");
  }

  @Test
  void translateStep_stepLevelTimeout_shouldOverrideWorkflow() {
    WorkflowPolicy workflow = new WorkflowPolicy(null, null, null, null);
    StepPolicy step =
        new StepPolicy(null, TimeoutMethod.class.getAnnotation(Timeout.class), null, null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);

    assertThat(builder.getTimeout()).isEqualTo("1h");
  }

  @Test
  void parseDurationSeconds_goDurations_shouldConvertToSeconds() {
    assertThat(PolicyTranslator.parseDurationSeconds("30s")).isEqualTo(30);
    assertThat(PolicyTranslator.parseDurationSeconds("5m")).isEqualTo(300);
    assertThat(PolicyTranslator.parseDurationSeconds("1h")).isEqualTo(3600);
    assertThat(PolicyTranslator.parseDurationSeconds("1h30m")).isEqualTo(5400);
  }

  @Test
  void parseDurationSeconds_iso8601_shouldConvertToSeconds() {
    assertThat(PolicyTranslator.parseDurationSeconds("PT5S")).isEqualTo(5);
    assertThat(PolicyTranslator.parseDurationSeconds("PT2M")).isEqualTo(120);
  }

  @Test
  void parseDurationSeconds_invalidFormat_shouldThrow() {
    assertThatThrownBy(() -> PolicyTranslator.parseDurationSeconds("abc"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("abc");
  }

  @Test
  void parseDurationSeconds_nullOrBlank_shouldThrow() {
    assertThatThrownBy(() -> PolicyTranslator.parseDurationSeconds(null))
        .isInstanceOf(HatchetArgumentException.class);
    assertThatThrownBy(() -> PolicyTranslator.parseDurationSeconds(""))
        .isInstanceOf(HatchetArgumentException.class);
    assertThatThrownBy(() -> PolicyTranslator.parseDurationSeconds("  "))
        .isInstanceOf(HatchetArgumentException.class);
  }

  @Timeout(duration = "5m")
  static final class TimeoutClass {}

  @Timeout(duration = "1h")
  static final class TimeoutMethod {}
}
