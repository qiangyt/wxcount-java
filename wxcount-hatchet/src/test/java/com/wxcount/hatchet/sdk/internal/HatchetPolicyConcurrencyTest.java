/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.hatchet.workflows.WorkflowsProto.CreateWorkflowStepOpts;
import com.hatchet.workflows.WorkflowsProto.CreateWorkflowVersionOpts;
import com.wxcount.hatchet.sdk.Concurrency;
import com.wxcount.hatchet.sdk.ConcurrencyStrategy;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.StepPolicy;
import com.wxcount.hatchet.sdk.WorkflowPolicy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HatchetPolicyConcurrencyTest {

  @Test
  void translateWorkflow_concurrencyWithKey_shouldPopulateMaxRunsAndCelExpression() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(
            null, null, null, ConcurrencyClass.class.getAnnotation(Concurrency.class));

    CreateWorkflowVersionOpts.Builder builder = PolicyTranslator.translateWorkflow(workflow);

    assertThat(builder.hasConcurrency()).isTrue();
    assertThat(builder.getConcurrency().getMaxRuns()).isEqualTo(5);
    assertThat(builder.getConcurrency().getExpression()).isEqualTo("input.tenantCode");
  }

  @Test
  void translateWorkflow_concurrencyWithoutKey_shouldHaveEmptyExpression() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(
            null, null, null, ConcurrencyEmpty.class.getAnnotation(Concurrency.class));

    CreateWorkflowVersionOpts.Builder builder = PolicyTranslator.translateWorkflow(workflow);

    assertThat(builder.hasConcurrency()).isTrue();
    assertThat(builder.getConcurrency().getMaxRuns()).isEqualTo(3);
    assertThat(builder.getConcurrency().getExpression()).isEmpty();
  }

  @Test
  void translateWorkflow_noConcurrency_shouldNotSetField() {
    WorkflowPolicy workflow = new WorkflowPolicy(null, null, null, null);

    CreateWorkflowVersionOpts.Builder builder = PolicyTranslator.translateWorkflow(workflow);

    assertThat(builder.hasConcurrency()).isFalse();
  }

  @Test
  void translateStep_stepLevelConcurrency_shouldBeSilentlyIgnored() {
    WorkflowPolicy workflow = new WorkflowPolicy(null, null, null, null);
    StepPolicy step =
        new StepPolicy(null, null, null, ConcurrencyClass.class.getAnnotation(Concurrency.class));

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);

    assertThat(builder.getTimeout()).isEqualTo("30s");
    assertThat(builder.getRetries()).isEqualTo(3);
  }

  @Test
  void translateStep_noConcurrency_shouldBuildNormally() {
    WorkflowPolicy workflow = new WorkflowPolicy(null, null, null, null);
    StepPolicy step = new StepPolicy(null, null, null, null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);

    assertThat(builder.getTimeout()).isEqualTo("30s");
  }

  @Test
  void translateKey_unsupportedSpelExpression_shouldThrow() {
    assertThatThrownBy(() -> PolicyTranslator.translateKey("${input.tenantCode + '!'}"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("unsupported SpEL key");
    assertThatThrownBy(() -> PolicyTranslator.translateKey("tenantCode"))
        .isInstanceOf(HatchetArgumentException.class);
    assertThatThrownBy(() -> PolicyTranslator.translateKey("${input.}"))
        .isInstanceOf(HatchetArgumentException.class);
  }

  @Test
  void translateKey_legalSpelKey_shouldReturnCelKey() {
    assertThat(PolicyTranslator.translateKey("${input.tenantCode}")).isEqualTo("input.tenantCode");
    assertThat(PolicyTranslator.translateKey("${input.user.id}")).isEqualTo("input.user.id");
  }

  @Test
  void translateKey_nullOrBlank_shouldReturnEmptyString() {
    assertThat(PolicyTranslator.translateKey(null)).isEmpty();
    assertThat(PolicyTranslator.translateKey("")).isEmpty();
    assertThat(PolicyTranslator.translateKey("   ")).isEmpty();
  }

  @Test
  void translateWorkflow_concurrencyGroupRoundRobin_shouldPopulateLimitStrategy() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(
            null, null, null, ConcurrencyGroupRoundRobin.class.getAnnotation(Concurrency.class));

    CreateWorkflowVersionOpts.Builder builder = PolicyTranslator.translateWorkflow(workflow);

    assertThat(builder.hasConcurrency()).isTrue();
    assertThat(builder.getConcurrency().getMaxRuns()).isEqualTo(2);
    assertThat(builder.getConcurrency().getExpression()).isEqualTo("input.groupKey");
    assertThat(builder.getConcurrency().getLimitStrategy())
        .isEqualTo(com.hatchet.workflows.WorkflowsProto.ConcurrencyLimitStrategy.GROUP_ROUND_ROBIN);
  }

  @Test
  void translateWorkflow_concurrencyCancelNewest_shouldPopulateLimitStrategy() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(
            null, null, null, ConcurrencyCancelNewest.class.getAnnotation(Concurrency.class));

    CreateWorkflowVersionOpts.Builder builder = PolicyTranslator.translateWorkflow(workflow);

    assertThat(builder.hasConcurrency()).isTrue();
    assertThat(builder.getConcurrency().getMaxRuns()).isEqualTo(1);
    assertThat(builder.getConcurrency().getLimitStrategy())
        .isEqualTo(com.hatchet.workflows.WorkflowsProto.ConcurrencyLimitStrategy.CANCEL_NEWEST);
  }

  @Test
  void translateWorkflow_concurrencyDefaultStrategy_shouldBeCancelInProgress() {
    WorkflowPolicy workflow =
        new WorkflowPolicy(
            null, null, null, ConcurrencyDefaultStrategy.class.getAnnotation(Concurrency.class));

    CreateWorkflowVersionOpts.Builder builder = PolicyTranslator.translateWorkflow(workflow);

    assertThat(builder.hasConcurrency()).isTrue();
    assertThat(builder.getConcurrency().getLimitStrategy())
        .isEqualTo(
            com.hatchet.workflows.WorkflowsProto.ConcurrencyLimitStrategy.CANCEL_IN_PROGRESS);
  }

  @Concurrency(maxRuns = 5, key = "${input.tenantCode}")
  static final class ConcurrencyClass {}

  @Concurrency(maxRuns = 3, key = "")
  static final class ConcurrencyEmpty {}

  @Concurrency(
      maxRuns = 2,
      key = "${input.groupKey}",
      strategy = ConcurrencyStrategy.GROUP_ROUND_ROBIN)
  static final class ConcurrencyGroupRoundRobin {}

  @Concurrency(maxRuns = 1, strategy = ConcurrencyStrategy.CANCEL_NEWEST)
  static final class ConcurrencyCancelNewest {}

  @Concurrency(maxRuns = 2, key = "${input.tenantCode}")
  static final class ConcurrencyDefaultStrategy {}
}
