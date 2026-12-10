/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.time.Duration;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowBuilderEvictionPolicyTest {

  @Test
  void from_noEvictionAttributes_shouldUseDefaultPolicy() {
    WorkflowDefinition def = WorkflowBuilder.from(DefaultEvictionWorkflow.class);

    EvictionPolicy policy = def.evictionPolicy();
    assertThat(policy.ttl()).isEqualTo(Duration.ofMinutes(15));
    assertThat(policy.allowCapacityEviction()).isTrue();
    assertThat(policy.priority()).isZero();
  }

  @Test
  void from_customEvictionAttributes_shouldReflectDeclaredValues() {
    WorkflowDefinition def = WorkflowBuilder.from(CustomEvictionWorkflow.class);

    EvictionPolicy policy = def.evictionPolicy();
    assertThat(policy.ttl()).isEqualTo(Duration.ofSeconds(300));
    assertThat(policy.allowCapacityEviction()).isFalse();
    assertThat(policy.priority()).isEqualTo(1);
  }

  @Test
  void from_zeroTtl_shouldFailFastWithWorkflowName() {
    assertThatThrownBy(() -> WorkflowBuilder.from(ZeroTtlWorkflow.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("evictionTtlSeconds")
        .hasMessageContaining("zero-ttl-workflow")
        .extracting(ex -> ((HatchetStateException) ex).getErrorCode())
        .isEqualTo(HatchetErrorCode.EVICTION_POLICY_INVALID);
  }

  @Test
  void from_negativeTtl_shouldFailFast() {
    assertThatThrownBy(() -> WorkflowBuilder.from(NegativeTtlWorkflow.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("evictionTtlSeconds")
        .hasMessageContaining("negative-ttl-workflow")
        .extracting(ex -> ((HatchetStateException) ex).getErrorCode())
        .isEqualTo(HatchetErrorCode.EVICTION_POLICY_INVALID);
  }

  @Test
  void from_negativePriority_shouldFailFastWithWorkflowName() {
    assertThatThrownBy(() -> WorkflowBuilder.from(NegativePriorityWorkflow.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("evictionPriority")
        .hasMessageContaining("negative-priority-workflow")
        .extracting(ex -> ((HatchetStateException) ex).getErrorCode())
        .isEqualTo(HatchetErrorCode.EVICTION_POLICY_INVALID);
  }

  @Workflow(name = "default-eviction-workflow", version = "v1")
  static final class DefaultEvictionWorkflow {

    @Step(actionId = "step1", order = 1)
    public void step1(StepContext ctx) {}
  }

  @Workflow(
      name = "custom-eviction-workflow",
      version = "v1",
      evictionTtlSeconds = 300,
      allowCapacityEviction = false,
      evictionPriority = 1)
  static final class CustomEvictionWorkflow {

    @Step(actionId = "step1", order = 1)
    public void step1(StepContext ctx) {}
  }

  @Workflow(name = "zero-ttl-workflow", version = "v1", evictionTtlSeconds = 0)
  static final class ZeroTtlWorkflow {

    @Step(actionId = "step1", order = 1)
    public void step1(StepContext ctx) {}
  }

  @Workflow(name = "negative-ttl-workflow", version = "v1", evictionTtlSeconds = -1)
  static final class NegativeTtlWorkflow {

    @Step(actionId = "step1", order = 1)
    public void step1(StepContext ctx) {}
  }

  @Workflow(name = "negative-priority-workflow", version = "v1", evictionPriority = -1)
  static final class NegativePriorityWorkflow {

    @Step(actionId = "step1", order = 1)
    public void step1(StepContext ctx) {}
  }
}
