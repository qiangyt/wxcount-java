/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HatchetErrorCodeTest {

  @Test
  void cycleDetected_shouldHaveStableCodeAttributes() {
    assertThat(HatchetErrorCode.CYCLE_DETECTED.modulePrefix()).isEqualTo("HATCHET");
    assertThat(HatchetErrorCode.CYCLE_DETECTED.sequence()).isEqualTo(5007);
    assertThat(HatchetErrorCode.CYCLE_DETECTED.messageKey()).isEqualTo("hatchet.cycle_detected");
    assertThat(HatchetErrorCode.CYCLE_DETECTED.httpStatus()).isEqualTo(400);
    assertThat(HatchetErrorCode.CYCLE_DETECTED.code()).isEqualTo("HATCHET-5007");
  }

  @Test
  void parentOutputMissing_shouldHaveStableCodeAttributes() {
    assertThat(HatchetErrorCode.PARENT_OUTPUT_MISSING.modulePrefix()).isEqualTo("HATCHET");
    assertThat(HatchetErrorCode.PARENT_OUTPUT_MISSING.sequence()).isEqualTo(5008);
    assertThat(HatchetErrorCode.PARENT_OUTPUT_MISSING.messageKey())
        .isEqualTo("hatchet.parent_output_missing");
    assertThat(HatchetErrorCode.PARENT_OUTPUT_MISSING.httpStatus()).isEqualTo(400);
    assertThat(HatchetErrorCode.PARENT_OUTPUT_MISSING.code()).isEqualTo("HATCHET-5008");
  }

  @Test
  void onFailureStepNotFound_shouldHaveStableCodeAttributes() {
    assertThat(HatchetErrorCode.ON_FAILURE_STEP_NOT_FOUND.modulePrefix()).isEqualTo("HATCHET");
    assertThat(HatchetErrorCode.ON_FAILURE_STEP_NOT_FOUND.sequence()).isEqualTo(5009);
    assertThat(HatchetErrorCode.ON_FAILURE_STEP_NOT_FOUND.messageKey())
        .isEqualTo("hatchet.on_failure_step_not_found");
    assertThat(HatchetErrorCode.ON_FAILURE_STEP_NOT_FOUND.httpStatus()).isEqualTo(400);
    assertThat(HatchetErrorCode.ON_FAILURE_STEP_NOT_FOUND.code()).isEqualTo("HATCHET-5009");
  }

  @Test
  void duplicateActionId_shouldHaveStableCodeAttributes() {
    assertThat(HatchetErrorCode.DUPLICATE_ACTION_ID.modulePrefix()).isEqualTo("HATCHET");
    assertThat(HatchetErrorCode.DUPLICATE_ACTION_ID.sequence()).isEqualTo(5010);
    assertThat(HatchetErrorCode.DUPLICATE_ACTION_ID.messageKey())
        .isEqualTo("hatchet.duplicate_action_id");
    assertThat(HatchetErrorCode.DUPLICATE_ACTION_ID.httpStatus()).isEqualTo(400);
    assertThat(HatchetErrorCode.DUPLICATE_ACTION_ID.code()).isEqualTo("HATCHET-5010");
  }

  @Test
  void conditionGroupInvalid_shouldHaveStableCodeAttributes() {
    assertThat(HatchetErrorCode.CONDITION_GROUP_INVALID.modulePrefix()).isEqualTo("HATCHET");
    assertThat(HatchetErrorCode.CONDITION_GROUP_INVALID.sequence()).isEqualTo(5012);
    assertThat(HatchetErrorCode.CONDITION_GROUP_INVALID.messageKey())
        .isEqualTo("hatchet.condition_group_invalid");
    assertThat(HatchetErrorCode.CONDITION_GROUP_INVALID.httpStatus()).isEqualTo(400);
    assertThat(HatchetErrorCode.CONDITION_GROUP_INVALID.code()).isEqualTo("HATCHET-5012");
  }

  @Test
  void conditionOrphaned_shouldHaveStableCodeAttributes() {
    assertThat(HatchetErrorCode.CONDITION_ORPHANED.modulePrefix()).isEqualTo("HATCHET");
    assertThat(HatchetErrorCode.CONDITION_ORPHANED.sequence()).isEqualTo(5013);
    assertThat(HatchetErrorCode.CONDITION_ORPHANED.messageKey())
        .isEqualTo("hatchet.condition_orphaned");
    assertThat(HatchetErrorCode.CONDITION_ORPHANED.httpStatus()).isEqualTo(400);
    assertThat(HatchetErrorCode.CONDITION_ORPHANED.code()).isEqualTo("HATCHET-5013");
  }

  @Test
  void runEvicted_shouldHaveStableCodeAttributes() {
    assertThat(HatchetErrorCode.RUN_EVICTED.modulePrefix()).isEqualTo("HATCHET");
    assertThat(HatchetErrorCode.RUN_EVICTED.sequence()).isEqualTo(5016);
    assertThat(HatchetErrorCode.RUN_EVICTED.messageKey()).isEqualTo("hatchet.run_evicted");
    assertThat(HatchetErrorCode.RUN_EVICTED.httpStatus()).isEqualTo(409);
    assertThat(HatchetErrorCode.RUN_EVICTED.code()).isEqualTo("HATCHET-5016");
  }

  @Test
  void runEvictedException_shouldCarryRunEvictedCode() {
    HatchetRunEvictedException e =
        new HatchetRunEvictedException("v1 server evict: taskId=t reason=r");
    assertThat(e.getErrorCode()).isEqualTo(HatchetErrorCode.RUN_EVICTED);
    assertThat(e.getHttpStatus()).isEqualTo(409);
    assertThat(e.getMessage()).isEqualTo("v1 server evict: taskId=t reason=r");
  }

  @Test
  void runEvictedException_withCause_keepsCauseAndCode() {
    InterruptedException cause = new InterruptedException("interrupted");
    HatchetRunEvictedException e =
        new HatchetRunEvictedException("durable run evicted while waiting: key=t:1", cause);
    assertThat(e.getErrorCode()).isEqualTo(HatchetErrorCode.RUN_EVICTED);
    assertThat(e.getMessage()).isEqualTo("durable run evicted while waiting: key=t:1");
    assertThat(e.getCause()).isSameAs(cause);
  }

  @Test
  void from_cyclicWorkflow_shouldThrowStateExceptionWithCycleDetectedCode() {
    assertThatThrownBy(() -> WorkflowBuilder.from(CyclicWorkflowFixture.class))
        .isInstanceOf(HatchetStateException.class)
        .extracting(ex -> ((HatchetStateException) ex).getErrorCode())
        .isEqualTo(HatchetErrorCode.CYCLE_DETECTED);
  }

  @Test
  void taskOutput_missingParent_shouldThrowStateExceptionWithParentOutputMissingCode() {
    Action action = new Action("test:step", "run-001", "task-run-001", "{}");
    Map<String, String> parents = new HashMap<>();
    StepContext ctx = new StepContext(action, new PojoStructMapper(), new HashMap<>(), parents);

    assertThatThrownBy(() -> ctx.taskOutput("nonexistent", ParseIr.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("nonexistent")
        .extracting(ex -> ((HatchetStateException) ex).getErrorCode())
        .isEqualTo(HatchetErrorCode.PARENT_OUTPUT_MISSING);
  }

  @Workflow(name = "error-code-cycle-fixture", version = "v1")
  static final class CyclicWorkflowFixture {

    @Step(
        actionId = "wf:A",
        order = 1,
        parents = {"B"},
        readableId = "A")
    public void stepA(StepContext ctx) {}

    @Step(
        actionId = "wf:B",
        order = 2,
        parents = {"A"},
        readableId = "B")
    public void stepB(StepContext ctx) {}
  }

  record ParseIr(String rawText, int tokens) {}
}
