/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.DagCycleDetector;
import com.wxcount.hatchet.sdk.StepDefinition;
import com.wxcount.hatchet.sdk.WorkflowBuilder;
import com.wxcount.hatchet.sdk.WorkflowDefinition;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DagPipelineSampleTest {

  @Test
  void from_dagPipelineSample_shouldProduceCorrectDagDefinition() {
    WorkflowDefinition def = WorkflowBuilder.from(DagPipelineSample.class);

    assertThat(def.name()).isEqualTo(DagPipelineSample.WORKFLOW_NAME);
    assertThat(def.version()).isEqualTo(DagPipelineSample.WORKFLOW_VERSION);
    assertThat(def.kind()).isEqualTo("DAG");

    List<StepDefinition> steps = def.steps();
    assertThat(steps).hasSize(4);
    assertThat(steps)
        .extracting(StepDefinition::readableId)
        .containsExactly("extract", "classify", "summarize", "format");

    StepDefinition extract = steps.get(0);
    StepDefinition classify = steps.get(1);
    StepDefinition summarize = steps.get(2);
    StepDefinition format = steps.get(3);

    assertThat(extract.parents()).isEmpty();
    assertThat(classify.parents()).containsExactly("extract");
    assertThat(summarize.parents()).containsExactly("extract");
    assertThat(format.parents()).containsExactly("classify", "summarize");

    assertThat(extract.actionId()).isEqualTo(DagPipelineSample.EXTRACT_ACTION_ID);
    assertThat(classify.actionId()).isEqualTo(DagPipelineSample.CLASSIFY_ACTION_ID);
    assertThat(summarize.actionId()).isEqualTo(DagPipelineSample.SUMMARIZE_ACTION_ID);
    assertThat(format.actionId()).isEqualTo(DagPipelineSample.FORMAT_ACTION_ID);
  }

  @Test
  void detectCycle_dagPipelineSteps_shouldBeNull() {
    WorkflowDefinition def = WorkflowBuilder.from(DagPipelineSample.class);

    assertThat(DagCycleDetector.detectCycle(def.steps())).isNull();
  }
}
