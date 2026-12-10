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

class CnfOrGroupSampleTest {

  @Test
  void from_cnfOrGroupSample_shouldProduceCorrectTopology() {
    WorkflowDefinition def = WorkflowBuilder.from(CnfOrGroupSample.class);

    assertThat(def.name()).isEqualTo(CnfOrGroupSample.WORKFLOW_NAME);
    assertThat(def.version()).isEqualTo(CnfOrGroupSample.WORKFLOW_VERSION);

    List<StepDefinition> steps = def.steps();
    assertThat(steps).hasSize(2);
    assertThat(steps)
        .extracting(StepDefinition::readableId)
        .containsExactly(CnfOrGroupSample.PRODUCE_READABLE_ID, CnfOrGroupSample.GATED_READABLE_ID);

    StepDefinition produce = steps.get(0);
    StepDefinition gated = steps.get(1);

    assertThat(produce.parents()).isEmpty();
    assertThat(gated.parents()).containsExactly(CnfOrGroupSample.PRODUCE_READABLE_ID);

    assertThat(produce.actionId()).isEqualTo(CnfOrGroupSample.PRODUCE_ACTION_ID);
    assertThat(gated.actionId()).isEqualTo(CnfOrGroupSample.GATED_ACTION_ID);

    assertThat(produce.conditions()).isEmpty();
    assertThat(DagCycleDetector.detectCycle(steps)).isNull();
  }

  @Test
  void from_cnfOrGroupSample_shouldParseThreeConditionsInOneOrGroup() {
    WorkflowDefinition def = WorkflowBuilder.from(CnfOrGroupSample.class);
    StepDefinition gated = def.steps().get(1);

    List<MatchCondition> conditions = gated.conditions();
    assertThat(conditions).hasSize(3);

    assertThat(conditions.get(0)).isInstanceOf(MatchCondition.ParentOverrideCondition.class);
    assertThat(conditions.get(1)).isInstanceOf(MatchCondition.SleepCondition.class);
    assertThat(conditions.get(2)).isInstanceOf(MatchCondition.UserEventCondition.class);

    MatchCondition.ParentOverrideCondition parentOverride =
        (MatchCondition.ParentOverrideCondition) conditions.get(0);
    assertThat(parentOverride.parent()).isEqualTo(CnfOrGroupSample.PRODUCE_READABLE_ID);
    assertThat(parentOverride.expression()).isEqualTo("output.skip == true");
    assertThat(parentOverride.action()).isEqualTo(MatchCondition.ConditionAction.SKIP);
    assertThat(parentOverride.orGroupId()).isEqualTo(CnfOrGroupSample.OR_GROUP_ID);

    MatchCondition.SleepCondition sleep = (MatchCondition.SleepCondition) conditions.get(1);
    assertThat(sleep.duration()).isEqualTo(CnfOrGroupSample.SLEEP_DURATION);
    assertThat(sleep.orGroupId()).isEqualTo(CnfOrGroupSample.OR_GROUP_ID);

    MatchCondition.UserEventCondition userEvent =
        (MatchCondition.UserEventCondition) conditions.get(2);
    assertThat(userEvent.eventKey()).isEqualTo(CnfOrGroupSample.EVENT_KEY);
    assertThat(userEvent.scope()).isEqualTo("");
    assertThat(userEvent.orGroupId()).isEqualTo(CnfOrGroupSample.OR_GROUP_ID);

    assertThat(conditions)
        .allMatch(
            c -> {
              if (c instanceof MatchCondition.ParentOverrideCondition poc) {
                return CnfOrGroupSample.OR_GROUP_ID.equals(poc.orGroupId());
              }
              if (c instanceof MatchCondition.SleepCondition sc) {
                return CnfOrGroupSample.OR_GROUP_ID.equals(sc.orGroupId());
              }
              if (c instanceof MatchCondition.UserEventCondition uec) {
                return CnfOrGroupSample.OR_GROUP_ID.equals(uec.orGroupId());
              }
              return false;
            });
  }
}
