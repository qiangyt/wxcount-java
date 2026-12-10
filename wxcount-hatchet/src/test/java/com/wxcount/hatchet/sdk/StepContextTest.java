/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StepContextTest {

  private static final String TEST_ACTION_ID = "test:step";
  private static final String TEST_RUN_ID = "run-001";
  private static final String TEST_TASK_RUN_ID = "task-run-001";
  private static final String PARSE_STEP_READABLE_ID = "parse-1";

  private StepContext ctx;
  private final PojoStructMapper mapper = new PojoStructMapper();

  @BeforeEach
  void setUp() {
    ctx = newCtx(TEST_TASK_RUN_ID, "{}", new HashMap<>());
  }

  private StepContext newCtx(String taskRunId, String payload, Map<String, String> parents) {
    Action action = new Action(TEST_ACTION_ID, TEST_RUN_ID, taskRunId, payload);
    return new StepContext(action, mapper, new HashMap<>(), parents);
  }

  @Test
  void input_shouldDeserializeActionPayloadAsPojo() {
    SampleInput payload = new SampleInput("t-001", 42L);
    String json = mapper.toJson(payload);
    StepContext ctxWithPayload = newCtx(TEST_TASK_RUN_ID, json, new HashMap<>());

    SampleInput restored = ctxWithPayload.input(SampleInput.class);

    assertThat(restored).isEqualTo(payload);
  }

  @Test
  void input_emptyPayload_shouldThrowHatchetMappingException() {
    StepContext emptyPayloadCtx = newCtx(TEST_TASK_RUN_ID, "", new HashMap<>());

    assertThatThrownBy(() -> emptyPayloadCtx.input(SampleInput.class))
        .isInstanceOf(HatchetMappingException.class)
        .hasMessageContaining("action.actionPayload is empty");
  }

  @Test
  void input_nullClazz_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.input(null)).isInstanceOf(HatchetArgumentException.class);
  }

  @Test
  void input_invalidJson_shouldThrowHatchetMappingException() {
    StepContext badJsonCtx = newCtx(TEST_TASK_RUN_ID, "{not-json", new HashMap<>());

    assertThatThrownBy(() -> badJsonCtx.input(SampleInput.class))
        .isInstanceOf(HatchetMappingException.class);
  }

  @Test
  void runId_shouldReturnWorkflowRunId() {
    assertThat(ctx.runId()).isEqualTo(TEST_RUN_ID);
  }

  @Test
  void actionId_shouldReturnActionId() {
    assertThat(ctx.actionId()).isEqualTo(TEST_ACTION_ID);
  }

  @Test
  void taskRunExternalId_shouldReturnTaskRunExternalId() {
    assertThat(ctx.taskRunExternalId()).isEqualTo(TEST_TASK_RUN_ID);
  }

  @Test
  void taskOutput_withInitialParentsFromEngine_shouldRestorePojo() {
    ParseIR ir = new ParseIR("doc-content", 42);
    String json = mapper.toJson(ir);

    Map<String, String> step2Initial = new LinkedHashMap<>();
    step2Initial.put(PARSE_STEP_READABLE_ID, json);
    StepContext step2Ctx = newCtx("task-run-002", "{}", step2Initial);

    ParseIR restored = step2Ctx.taskOutput(PARSE_STEP_READABLE_ID, ParseIR.class);
    assertThat(restored).isEqualTo(ir);
  }

  @Test
  void taskOutput_unknownParentReadableId_shouldThrowParentOutputMissingStateException() {
    assertThatThrownBy(() -> ctx.taskOutput("does-not-exist", ParseIR.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("does-not-exist")
        .extracting(ex -> ((HatchetStateException) ex).getErrorCode())
        .isEqualTo(HatchetErrorCode.PARENT_OUTPUT_MISSING);
  }

  @Test
  void taskOutput_nullParentReadableId_shouldThrow() {
    assertThatThrownBy(() -> ctx.taskOutput(null, ParseIR.class))
        .isInstanceOf(HatchetArgumentException.class);
  }

  @Test
  void taskOutput_blankParentReadableId_shouldThrow() {
    assertThatThrownBy(() -> ctx.taskOutput("  ", ParseIR.class))
        .isInstanceOf(HatchetArgumentException.class);
  }

  @Test
  void taskOutput_nullClazz_shouldThrow() {
    assertThatThrownBy(() -> ctx.taskOutput(PARSE_STEP_READABLE_ID, null))
        .isInstanceOf(HatchetArgumentException.class);
  }

  @Test
  void taskOutput_invalidJsonInParents_shouldThrowHatchetMappingException() {
    Map<String, String> step2Initial = new LinkedHashMap<>();
    step2Initial.put(PARSE_STEP_READABLE_ID, "{not-json");
    StepContext step2Ctx = newCtx("task-run-002", "{}", step2Initial);

    assertThatThrownBy(() -> step2Ctx.taskOutput(PARSE_STEP_READABLE_ID, ParseIR.class))
        .isInstanceOf(HatchetMappingException.class);
  }

  @Test
  void constructor_nullAction_shouldThrow() {
    assertThatThrownBy(() -> new StepContext(null, mapper, new HashMap<>(), new HashMap<>()))
        .isInstanceOf(HatchetArgumentException.class);
  }

  @Test
  void parentOutput_singleParent_shouldRestorePojo() {
    ParseIR ir = new ParseIR("doc-content", 42);
    String json = mapper.toJson(ir);

    Map<String, String> single = new LinkedHashMap<>();
    single.put(PARSE_STEP_READABLE_ID, json);
    StepContext singleParentCtx = newCtx("task-run-003", "{}", single);

    ParseIR restored = singleParentCtx.parentOutput(ParseIR.class);
    assertThat(restored).isEqualTo(ir);
  }

  @Test
  void parentOutput_noParent_shouldThrowParentOutputMissingStateException() {
    assertThatThrownBy(() -> ctx.parentOutput(ParseIR.class))
        .isInstanceOf(HatchetStateException.class)
        .extracting(ex -> ((HatchetStateException) ex).getErrorCode())
        .isEqualTo(HatchetErrorCode.PARENT_OUTPUT_MISSING);
  }

  @Test
  void parentOutput_multipleParents_shouldThrowArgumentException() {
    Map<String, String> multiple = new LinkedHashMap<>();
    multiple.put(PARSE_STEP_READABLE_ID, mapper.toJson(new ParseIR("a", 1)));
    multiple.put("classify-1", mapper.toJson(new ParseIR("b", 2)));
    StepContext multiParentCtx = newCtx("task-run-004", "{}", multiple);

    assertThatThrownBy(() -> multiParentCtx.parentOutput(ParseIR.class))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("multiple parent outputs available");
  }

  @Test
  void parentOutput_nullClazz_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.parentOutput(null)).isInstanceOf(HatchetArgumentException.class);
  }

  record ParseIR(String rawText, int tokens) {}

  record SampleInput(String tenantCode, long count) {}
}
