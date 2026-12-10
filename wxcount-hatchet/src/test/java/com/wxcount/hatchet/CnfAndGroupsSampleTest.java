/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.DagCycleDetector;
import com.wxcount.hatchet.sdk.MatchCondition;
import com.wxcount.hatchet.sdk.StepDefinition;
import com.wxcount.hatchet.sdk.WorkflowBuilder;
import com.wxcount.hatchet.sdk.WorkflowDefinition;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CnfAndGroupsSampleTest {

  @Test
  void from_cnfAndGroupsSample_shouldProduceCorrectTopology() {
    WorkflowDefinition def = WorkflowBuilder.from(CnfAndGroupsSample.class);

    assertThat(def.name()).isEqualTo(CnfAndGroupsSample.WORKFLOW_NAME);
    assertThat(def.version()).isEqualTo(CnfAndGroupsSample.WORKFLOW_VERSION);

    List<StepDefinition> steps = def.steps();
    assertThat(steps).hasSize(2);
    assertThat(steps)
        .extracting(StepDefinition::readableId)
        .containsExactly(
            CnfAndGroupsSample.PRODUCE_READABLE_ID, CnfAndGroupsSample.GATED_READABLE_ID);

    StepDefinition produce = steps.get(0);
    StepDefinition gated = steps.get(1);

    assertThat(produce.parents()).isEmpty();
    assertThat(gated.parents()).containsExactly(CnfAndGroupsSample.PRODUCE_READABLE_ID);

    assertThat(produce.actionId()).isEqualTo(CnfAndGroupsSample.PRODUCE_ACTION_ID);
    assertThat(gated.actionId()).isEqualTo(CnfAndGroupsSample.GATED_ACTION_ID);

    assertThat(produce.conditions()).isEmpty();
    assertThat(DagCycleDetector.detectCycle(steps)).isNull();
  }

  @Test
  void from_cnfAndGroupsSample_shouldParseTwoConditionsAcrossTwoOrGroups() {
    WorkflowDefinition def = WorkflowBuilder.from(CnfAndGroupsSample.class);
    StepDefinition gated = def.steps().get(1);

    List<MatchCondition> conditions = gated.conditions();
    assertThat(conditions).hasSize(2);

    assertThat(conditions.get(0)).isInstanceOf(MatchCondition.SleepCondition.class);
    assertThat(conditions.get(1)).isInstanceOf(MatchCondition.UserEventCondition.class);

    assertThat(conditions).noneMatch(c -> c instanceof MatchCondition.ParentOverrideCondition);

    MatchCondition.SleepCondition sleep = (MatchCondition.SleepCondition) conditions.get(0);
    assertThat(sleep.duration()).isEqualTo(CnfAndGroupsSample.SLEEP_DURATION);
    assertThat(sleep.orGroupId()).isEqualTo(CnfAndGroupsSample.SLEEP_GROUP_ID);

    MatchCondition.UserEventCondition userEvent =
        (MatchCondition.UserEventCondition) conditions.get(1);
    assertThat(userEvent.eventKey()).isEqualTo(CnfAndGroupsSample.EVENT_KEY);
    assertThat(userEvent.scope()).isEqualTo("");
    assertThat(userEvent.orGroupId()).isEqualTo(CnfAndGroupsSample.EVENT_GROUP_ID);

    assertThat(sleep.orGroupId()).isNotEqualTo(userEvent.orGroupId());
    assertThat(CnfAndGroupsSample.EVENT_GROUP_ID).isNotEqualTo(CnfAndGroupsSample.SLEEP_GROUP_ID);
  }
}
