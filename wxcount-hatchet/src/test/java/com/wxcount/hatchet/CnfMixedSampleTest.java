/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.DagCycleDetector;
import com.wxcount.hatchet.sdk.MatchCondition;
import com.wxcount.hatchet.sdk.PojoStructMapper;
import com.wxcount.hatchet.sdk.StepDefinition;
import com.wxcount.hatchet.sdk.WorkflowBuilder;
import com.wxcount.hatchet.sdk.WorkflowDefinition;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CnfMixedSampleTest {

  @Test
  void from_cnfMixedSample_shouldProduceCorrectTopology() {
    WorkflowDefinition def = WorkflowBuilder.from(CnfMixedSample.class);

    assertThat(def.name()).isEqualTo(CnfMixedSample.WORKFLOW_NAME);
    assertThat(def.version()).isEqualTo(CnfMixedSample.WORKFLOW_VERSION);

    List<StepDefinition> steps = def.steps();
    assertThat(steps).hasSize(2);
    assertThat(steps)
        .extracting(StepDefinition::readableId)
        .containsExactly(CnfMixedSample.PRODUCE_READABLE_ID, CnfMixedSample.GATED_READABLE_ID);

    StepDefinition produce = steps.get(0);
    StepDefinition gated = steps.get(1);

    assertThat(produce.parents()).isEmpty();
    assertThat(gated.parents()).containsExactly(CnfMixedSample.PRODUCE_READABLE_ID);

    assertThat(produce.actionId()).isEqualTo(CnfMixedSample.PRODUCE_ACTION_ID);
    assertThat(gated.actionId()).isEqualTo(CnfMixedSample.GATED_ACTION_ID);

    assertThat(produce.conditions()).isEmpty();
    assertThat(DagCycleDetector.detectCycle(steps)).isNull();
  }

  @Test
  void from_cnfMixedSample_shouldParseThreeConditionsAcrossThreeDistinctOrGroups() {
    WorkflowDefinition def = WorkflowBuilder.from(CnfMixedSample.class);
    StepDefinition gated = def.steps().get(1);

    List<MatchCondition> conditions = gated.conditions();
    assertThat(conditions).hasSize(3);

    assertThat(conditions.get(0)).isInstanceOf(MatchCondition.ParentOverrideCondition.class);
    assertThat(conditions.get(1)).isInstanceOf(MatchCondition.SleepCondition.class);
    assertThat(conditions.get(2)).isInstanceOf(MatchCondition.UserEventCondition.class);

    MatchCondition.ParentOverrideCondition parentOverride =
        (MatchCondition.ParentOverrideCondition) conditions.get(0);
    assertThat(parentOverride.parent()).isEqualTo(CnfMixedSample.PRODUCE_READABLE_ID);
    assertThat(parentOverride.expression()).isEqualTo("output.abort == true");
    assertThat(parentOverride.action()).isEqualTo(MatchCondition.ConditionAction.SKIP);
    assertThat(parentOverride.orGroupId()).isEqualTo(CnfMixedSample.SKIP_GROUP_ID);

    MatchCondition.SleepCondition sleep = (MatchCondition.SleepCondition) conditions.get(1);
    assertThat(sleep.duration()).isEqualTo(CnfMixedSample.SLEEP_DURATION);
    assertThat(sleep.orGroupId()).isEqualTo(CnfMixedSample.SLEEP_GROUP_ID);

    MatchCondition.UserEventCondition userEvent =
        (MatchCondition.UserEventCondition) conditions.get(2);
    assertThat(userEvent.eventKey()).isEqualTo(CnfMixedSample.EVENT_KEY);
    assertThat(userEvent.scope()).isEqualTo("");
    assertThat(userEvent.orGroupId()).isEqualTo(CnfMixedSample.EVENT_GROUP_ID);

    assertThat(CnfMixedSample.SKIP_GROUP_ID).isNotEqualTo(CnfMixedSample.EVENT_GROUP_ID);
    assertThat(CnfMixedSample.SKIP_GROUP_ID).isNotEqualTo(CnfMixedSample.SLEEP_GROUP_ID);
    assertThat(CnfMixedSample.EVENT_GROUP_ID).isNotEqualTo(CnfMixedSample.SLEEP_GROUP_ID);
    assertThat(parentOverride.orGroupId()).isNotEqualTo(userEvent.orGroupId());
    assertThat(parentOverride.orGroupId()).isNotEqualTo(sleep.orGroupId());
    assertThat(userEvent.orGroupId()).isNotEqualTo(sleep.orGroupId());
  }

  @Test
  void mixedInput_deserialize_shouldDefaultAbortToFalseWhenMissing() {
    PojoStructMapper mapper = new PojoStructMapper();

    CnfMixedSample.MixedInput input = mapper.fromJson("{}", CnfMixedSample.MixedInput.class);

    assertThat(input.abort()).isFalse();
  }

  @Test
  void mixedInput_deserialize_shouldReadExplicitAbortFalse() {
    PojoStructMapper mapper = new PojoStructMapper();

    CnfMixedSample.MixedInput input =
        mapper.fromJson("{\"abort\": false}", CnfMixedSample.MixedInput.class);

    assertThat(input.abort()).isFalse();
  }

  @Test
  void mixedInput_deserialize_shouldReadExplicitAbortTrue() {
    PojoStructMapper mapper = new PojoStructMapper();

    CnfMixedSample.MixedInput input =
        mapper.fromJson("{\"abort\": true}", CnfMixedSample.MixedInput.class);

    assertThat(input.abort()).isTrue();
  }
}
