/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.hatchet.v1.workflows.V1WorkflowsProto.ConcurrencyLimitStrategy;
import com.hatchet.v1.workflows.V1WorkflowsProto.CreateWorkflowVersionRequest;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HatchetClientV1ConcurrencyTest {

  @Test
  void translate_groupRoundRobin_shouldPopulateLimitStrategy() {
    WorkflowDefinition def =
        new WorkflowDefinition(
            "v1-rr",
            "v1",
            "",
            List.of(),
            List.of(),
            new WorkflowPolicy(
                null, null, null, GroupRoundRobinWorkflow.class.getAnnotation(Concurrency.class)),
            "FUNCTION",
            "",
            "",
            "",
            List.of(),
            EvictionPolicy.defaultPolicy());

    CreateWorkflowVersionRequest request =
        new HatchetClient.WorkflowRegistrar(GroupRoundRobinWorkflow.class).translate(def);

    assertThat(request.getConcurrencyArrList()).hasSize(1);
    assertThat(request.getConcurrencyArr(0).getMaxRuns()).isEqualTo(2);
    assertThat(request.getConcurrencyArr(0).getExpression()).isEqualTo("input.groupKey");
    assertThat(request.getConcurrencyArr(0).getLimitStrategy())
        .isEqualTo(ConcurrencyLimitStrategy.GROUP_ROUND_ROBIN);
  }

  @Test
  void translate_defaultStrategy_shouldBeCancelInProgress() {
    WorkflowDefinition def =
        new WorkflowDefinition(
            "v1-default",
            "v1",
            "",
            List.of(),
            List.of(),
            new WorkflowPolicy(
                null, null, null, DefaultStrategyWorkflow.class.getAnnotation(Concurrency.class)),
            "FUNCTION",
            "",
            "",
            "",
            List.of(),
            EvictionPolicy.defaultPolicy());

    CreateWorkflowVersionRequest request =
        new HatchetClient.WorkflowRegistrar(DefaultStrategyWorkflow.class).translate(def);

    assertThat(request.getConcurrencyArrList()).hasSize(1);
    assertThat(request.getConcurrencyArr(0).getMaxRuns()).isEqualTo(1);
    assertThat(request.getConcurrencyArr(0).getLimitStrategy())
        .isEqualTo(ConcurrencyLimitStrategy.CANCEL_IN_PROGRESS);
  }

  @Workflow(name = "v1-rr", version = "v1")
  @Concurrency(
      maxRuns = 2,
      key = "${input.groupKey}",
      strategy = ConcurrencyStrategy.GROUP_ROUND_ROBIN)
  static final class GroupRoundRobinWorkflow {}

  @Workflow(name = "v1-default", version = "v1")
  @Concurrency(maxRuns = 1)
  static final class DefaultStrategyWorkflow {}
}
