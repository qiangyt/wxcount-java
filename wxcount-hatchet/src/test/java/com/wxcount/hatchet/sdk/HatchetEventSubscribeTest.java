/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HatchetEventSubscribeTest {

  @Test
  void from_workflowWithEvents_shouldExtractEventList() {
    WorkflowDefinition def = WorkflowBuilder.from(EventWorkflow.class);

    assertThat(def.events()).containsExactly("knowledge.published", "user.created");
  }

  @Test
  void from_workflowWithoutEvents_shouldHaveEmptyList() {
    WorkflowDefinition def = WorkflowBuilder.from(NoEventWorkflow.class);

    assertThat(def.events()).isEmpty();
  }

  @Test
  void from_workflowWithSingleEvent_shouldExtractOneEvent() {
    WorkflowDefinition def = WorkflowBuilder.from(SingleEventWorkflow.class);

    assertThat(def.events()).containsExactly("single.event");
  }

  @Test
  void from_workflowWithCronAndEvents_shouldExtractBoth() {
    WorkflowDefinition def = WorkflowBuilder.from(CronAndEventWorkflow.class);

    assertThat(def.cron()).isEqualTo("0 */5 * * * *");
    assertThat(def.events()).containsExactly("tick.done");
  }

  @Test
  void from_twoDecoupledWorkflows_shouldNotCrossContaminate() {
    WorkflowDefinition a = WorkflowBuilder.from(CronProducerWorkflow.class);
    WorkflowDefinition b = WorkflowBuilder.from(EventConsumerWorkflow.class);

    assertThat(a.name()).isEqualTo("cron-producer");
    assertThat(a.cron()).isEqualTo("0 */5 * * * *");
    assertThat(a.events()).isEmpty();

    assertThat(b.name()).isEqualTo("event-consumer");
    assertThat(b.cron()).isEmpty();
    assertThat(b.events()).containsExactly("tick.done");
  }

  @Workflow(
      name = "event-wf",
      version = "v1",
      events = {"knowledge.published", "user.created"})
  static final class EventWorkflow {

    @Step(actionId = "event-wf:react", order = 1)
    public void react(StepContext ctx) {}
  }

  @Workflow(name = "no-event", version = "v1")
  static final class NoEventWorkflow {

    @Step(actionId = "no-event:one", order = 1)
    public void one(StepContext ctx) {}
  }

  @Workflow(
      name = "single-event",
      version = "v1",
      events = {"single.event"})
  static final class SingleEventWorkflow {

    @Step(actionId = "single:one", order = 1)
    public void one(StepContext ctx) {}
  }

  @Workflow(
      name = "cron-and-event",
      version = "v1",
      cron = "0 */5 * * * *",
      events = {"tick.done"})
  static final class CronAndEventWorkflow {

    @Step(actionId = "ce:one", order = 1)
    public void one(StepContext ctx) {}
  }

  @Workflow(name = "cron-producer", version = "v1", cron = "0 */5 * * * *")
  static final class CronProducerWorkflow {

    @Step(actionId = "producer:tick", order = 1)
    public void tick(StepContext ctx) {}
  }

  @Workflow(
      name = "event-consumer",
      version = "v1",
      events = {"tick.done"})
  static final class EventConsumerWorkflow {

    @Step(actionId = "consumer:react", order = 1)
    public void react(StepContext ctx) {}
  }
}
