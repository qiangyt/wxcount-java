/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.Concurrency;
import com.wxcount.hatchet.sdk.ConcurrencyStrategy;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.StepDefinition;
import com.wxcount.hatchet.sdk.WorkflowBuilder;
import com.wxcount.hatchet.sdk.WorkflowDefinition;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConcurrencyQueueSampleTest {

  @Test
  void from_concurrencyQueueSample_shouldProduceCorrectDefinition() {
    WorkflowDefinition def = WorkflowBuilder.from(ConcurrencyQueueSample.class);

    assertThat(def.name()).isEqualTo(ConcurrencyQueueSample.WORKFLOW_NAME);
    assertThat(def.version()).isEqualTo(ConcurrencyQueueSample.WORKFLOW_VERSION);

    assertThat(def.kind()).isEqualTo("FUNCTION");
    assertThat(def.steps()).hasSize(1);

    StepDefinition sleep = def.steps().get(0);
    assertThat(sleep.readableId()).isEqualTo(ConcurrencyQueueSample.SLEEP_READABLE_ID);
    assertThat(sleep.actionId()).isEqualTo(ConcurrencyQueueSample.SLEEP_ACTION_ID);
    assertThat(sleep.parents()).isEmpty();
  }

  @Test
  void from_concurrencyQueueSample_shouldDeclareGroupRoundRobinConcurrency() {
    Concurrency concurrency = ConcurrencyQueueSample.class.getAnnotation(Concurrency.class);

    assertThat(concurrency).isNotNull();
    assertThat(concurrency.maxRuns()).isEqualTo(2);
    assertThat(concurrency.key()).isEqualTo("${input.groupKey}");
    assertThat(concurrency.strategy()).isEqualTo(ConcurrencyStrategy.GROUP_ROUND_ROBIN);
  }

  @Test
  void queueInput_compactConstructor_shouldFailFastOnBlankGroupKeyAndClampNegativeSleepMs() {

    assertThatThrownBy(() -> new ConcurrencyQueueSample.QueueInput(null, 100L))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("groupKey");

    assertThatThrownBy(() -> new ConcurrencyQueueSample.QueueInput("  ", 100L))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("groupKey");

    ConcurrencyQueueSample.QueueInput clamped = new ConcurrencyQueueSample.QueueInput("g1", -50L);
    assertThat(clamped.sleepMs()).isZero();
    assertThat(clamped.groupKey()).isEqualTo("g1");

    ConcurrencyQueueSample.QueueInput ok = new ConcurrencyQueueSample.QueueInput("tenant-a", 500L);
    assertThat(ok.groupKey()).isEqualTo("tenant-a");
    assertThat(ok.sleepMs()).isEqualTo(500L);
  }
}
