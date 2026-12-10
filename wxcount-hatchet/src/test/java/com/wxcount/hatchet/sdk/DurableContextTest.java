/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.hatchet.sdk.internal.ChildSpawner;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DurableContextTest {

  private static final String TEST_ACTION_ID = "test:durable-step";
  private static final String TEST_RUN_ID = "run-dur-001";
  private static final String TEST_TASK_RUN_ID = "task-run-dur-001";
  private static final String EVENT_KEY = "user:update";
  private static final String EVENT_PAYLOAD = "{\"userId\":42}";

  private final PojoStructMapper mapper = new PojoStructMapper();
  private FakeDurableWaitChannel fakeChannel;
  private DurableContext ctx;
  private StepContext stepCtx;

  @BeforeEach
  void setUp() {
    fakeChannel = new FakeDurableWaitChannel();
    stepCtx = newStepContext("{\"tenantCode\":\"t-001\",\"count\":42}");
    ctx = new DurableContext(stepCtx, fakeChannel, false);
  }

  private StepContext newStepContext(String payload) {
    Action action = new Action(TEST_ACTION_ID, TEST_RUN_ID, TEST_TASK_RUN_ID, payload);
    return new StepContext(action, mapper, new java.util.HashMap<>(), new java.util.HashMap<>());
  }

  @Test
  void sleepFor_shouldTranslateToAbsoluteDeadline() {
    Instant before = Instant.now();
    Duration fiveMinutes = Duration.ofMinutes(5);

    ctx.sleepFor(fiveMinutes);

    assertThat(fakeChannel.lastConditions).hasSize(1);
    WaitCondition condition = fakeChannel.lastConditions.get(0);
    assertThat(condition.type()).isEqualTo(WaitCondition.Type.SLEEP);
    assertThat(condition.deadline()).isAfterOrEqualTo(before.plus(fiveMinutes));
    assertThat(condition.deadline())
        .isBeforeOrEqualTo(Instant.now().plus(fiveMinutes).plusSeconds(1));
  }

  @Test
  void sleepFor_nullDuration_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.sleepFor(null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("duration");
  }

  @Test
  void sleepFor_negativeDuration_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.sleepFor(Duration.ofMinutes(-1)))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("duration");
  }

  @Test
  void sleepFor_zeroDuration_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.sleepFor(Duration.ZERO))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("duration");
  }

  @Test
  void sleepUntil_shouldUseAbsoluteDeadlineDirectly() {

    Instant deadline = Instant.now().plus(Duration.ofDays(365));

    ctx.sleepUntil(deadline);

    assertThat(fakeChannel.lastConditions).hasSize(1);
    WaitCondition condition = fakeChannel.lastConditions.get(0);
    assertThat(condition.type()).isEqualTo(WaitCondition.Type.SLEEP);
    assertThat(condition.deadline()).isEqualTo(deadline);
  }

  @Test
  void sleepUntil_nullInstant_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.sleepUntil(null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("deadline");
  }

  @Test
  void sleepUntil_pastInstant_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.sleepUntil(Instant.now().minusSeconds(1)))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("deadline");
  }

  @Test
  void waitForEvent_shouldTranslateEventKeyAndReturnPayload() {
    fakeChannel.nextResult = WaitResult.event(EVENT_KEY, EVENT_PAYLOAD);

    String payload = ctx.waitForEvent(EVENT_KEY);

    assertThat(fakeChannel.lastConditions).hasSize(1);
    WaitCondition condition = fakeChannel.lastConditions.get(0);
    assertThat(condition.type()).isEqualTo(WaitCondition.Type.EVENT);
    assertThat(condition.eventKey()).isEqualTo(EVENT_KEY);
    assertThat(payload).isEqualTo(EVENT_PAYLOAD);
  }

  @Test
  void waitForEvent_typedVariant_shouldDeserializePayload() {
    fakeChannel.nextResult = WaitResult.event(EVENT_KEY, "{\"userId\":42,\"name\":\"Alice\"}");

    UserEvent payload = ctx.waitForEvent(EVENT_KEY, UserEvent.class);

    assertThat(payload.userId()).isEqualTo(42);
    assertThat(payload.name()).isEqualTo("Alice");
  }

  @Test
  void waitForEvent_nullKey_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.waitForEvent(null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("eventKey");
  }

  @Test
  void waitForEvent_blankKey_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.waitForEvent("  "))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("eventKey");
  }

  @Test
  void waitForEvent_typedVariant_primitiveClass_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.waitForEvent(EVENT_KEY, int.class))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("primitive")
        .hasMessageContaining("Integer");
  }

  @Test
  void waitForEvent_typedVariant_nullPayload_shouldReturnNull() {
    fakeChannel.nextResult = WaitResult.event(EVENT_KEY, null);

    UserEvent payload = ctx.waitForEvent(EVENT_KEY, UserEvent.class);

    assertThat(payload).isNull();
  }

  @Test
  void waitForEvent_typedVariant_nullKey_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.waitForEvent(null, UserEvent.class))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("eventKey");
  }

  @Test
  void waitForEvent_typedVariant_blankKey_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.waitForEvent("  ", UserEvent.class))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("eventKey");
  }

  @Test
  void waitForEvent_nullClazz_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.waitForEvent(EVENT_KEY, null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("clazz");
  }

  @Test
  void orGroup_sleepForAndWaitForEvent_shouldReturnFirstFired() {
    fakeChannel.nextResult = WaitResult.event(EVENT_KEY, EVENT_PAYLOAD);

    WaitResult result =
        ctx.or().sleepFor(Duration.ofMinutes(10)).or().waitForEvent(EVENT_KEY).join();

    assertThat(fakeChannel.lastConditions).hasSize(2);
    assertThat(fakeChannel.lastConditions.get(0).type()).isEqualTo(WaitCondition.Type.SLEEP);
    assertThat(fakeChannel.lastConditions.get(1).type()).isEqualTo(WaitCondition.Type.EVENT);
    assertThat(result.type()).isEqualTo(WaitResult.Type.EVENT);
    assertThat(result.eventKey()).isEqualTo(EVENT_KEY);
    assertThat(result.payload()).isEqualTo(EVENT_PAYLOAD);
  }

  @Test
  void orGroup_multipleSleepConditions_shouldReturnFirstFired() {
    Instant deadlineB = Instant.now().plusSeconds(600);
    fakeChannel.nextResult = WaitResult.sleep();

    WaitResult result =
        ctx.or().sleepFor(Duration.ofSeconds(300)).or().sleepUntil(deadlineB).join();

    assertThat(fakeChannel.lastConditions).hasSize(2);
    assertThat(result.type()).isEqualTo(WaitResult.Type.SLEEP);
  }

  @Test
  void orGroup_empty_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.or().join())
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("condition");
  }

  @Test
  void orGroup_sleepForNull_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.or().sleepFor(null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("duration");
  }

  @Test
  void orGroup_sleepForNegative_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.or().sleepFor(Duration.ofMinutes(-1)))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("duration");
  }

  @Test
  void orGroup_sleepForZero_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.or().sleepFor(Duration.ZERO))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("duration");
  }

  @Test
  void orGroup_sleepUntilNull_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.or().sleepUntil(null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("deadline");
  }

  @Test
  void orGroup_waitForEventNull_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.or().waitForEvent(null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("eventKey");
  }

  @Test
  void orGroup_waitForEventBlank_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.or().waitForEvent("  "))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("eventKey");
  }

  @Test
  void isReplaying_firstExecution_shouldReturnFalse() {
    assertThat(ctx.isReplaying()).isFalse();
  }

  @Test
  void isReplaying_replay_shouldReturnTrue() {
    DurableContext replayCtx = new DurableContext(stepCtx, fakeChannel, true);
    assertThat(replayCtx.isReplaying()).isTrue();
  }

  @Test
  void actionId_shouldDelegateToStepContext() {
    assertThat(ctx.actionId()).isEqualTo(TEST_ACTION_ID);
  }

  @Test
  void runId_shouldDelegateToStepContext() {
    assertThat(ctx.runId()).isEqualTo(TEST_RUN_ID);
  }

  @Test
  void taskRunExternalId_shouldDelegateToStepContext() {
    assertThat(ctx.taskRunExternalId()).isEqualTo(TEST_TASK_RUN_ID);
  }

  @Test
  void actionPayload_shouldDelegateToStepContext() {
    assertThat(ctx.actionPayload()).isEqualTo("{\"tenantCode\":\"t-001\",\"count\":42}");
  }

  @Test
  void input_shouldDelegateToStepContext() {
    SampleInput input = ctx.input(SampleInput.class);
    assertThat(input.tenantCode()).isEqualTo("t-001");
    assertThat(input.count()).isEqualTo(42L);
  }

  @Test
  void set_shouldDelegateToStepContext() {

    assertThatNoException().isThrownBy(() -> ctx.set("key1", new SampleInput("t-002", 99L)));
  }

  @Test
  void taskOutput_shouldDelegateToStepContext() {
    java.util.Map<String, String> parents = new java.util.LinkedHashMap<>();
    parents.put("parse-1", "{\"rawText\":\"doc\",\"tokens\":7}");
    StepContext step2 = newStepContextWithParents(parents);
    DurableContext durCtx = new DurableContext(step2, fakeChannel, false);

    ParseIR ir = durCtx.taskOutput("parse-1", ParseIR.class);
    assertThat(ir.rawText()).isEqualTo("doc");
    assertThat(ir.tokens()).isEqualTo(7);
  }

  @Test
  void parentOutput_shouldDelegateToStepContext() {
    java.util.Map<String, String> parents = new java.util.LinkedHashMap<>();
    parents.put("parse-1", "{\"rawText\":\"doc\",\"tokens\":7}");
    StepContext step2 = newStepContextWithParents(parents);
    DurableContext durCtx = new DurableContext(step2, fakeChannel, false);

    ParseIR ir = durCtx.parentOutput(ParseIR.class);
    assertThat(ir.rawText()).isEqualTo("doc");
    assertThat(ir.tokens()).isEqualTo(7);
  }

  @Test
  void constructor_nullStepContext_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> new DurableContext(null, fakeChannel, false))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("stepContext");
  }

  @Test
  void constructor_nullChannel_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> new DurableContext(stepCtx, null, false))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("channel");
  }

  @Test
  void eventPayload_eventWithPayload_shouldDeserialize() {
    WaitResult result = WaitResult.event("durable-sample:go", "{\"message\":\"hello\"}");

    EventPayload payload = ctx.eventPayload(result, EventPayload.class);

    assertThat(payload.message()).isEqualTo("hello");
  }

  @Test
  void eventPayload_eventWithNullPayload_shouldReturnNull() {
    WaitResult result = WaitResult.event("durable-sample:go", null);

    EventPayload payload = ctx.eventPayload(result, EventPayload.class);

    assertThat(payload).isNull();
  }

  @Test
  void eventPayload_sleepResult_shouldThrowHatchetArgumentException() {
    WaitResult result = WaitResult.sleep();

    assertThatThrownBy(() -> ctx.eventPayload(result, EventPayload.class))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("EVENT")
        .hasMessageContaining("SLEEP");
  }

  @Test
  void eventPayload_primitiveClass_shouldThrowHatchetArgumentException() {
    WaitResult result = WaitResult.event("durable-sample:go", "{\"message\":\"hello\"}");

    assertThatThrownBy(() -> ctx.eventPayload(result, int.class))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("primitive")
        .hasMessageContaining("Integer");
  }

  @Test
  void eventPayload_nullResult_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> ctx.eventPayload(null, EventPayload.class))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("result");
  }

  @Test
  void eventPayload_nullClazz_shouldThrowHatchetArgumentException() {
    WaitResult result = WaitResult.event("durable-sample:go", "{\"message\":\"hello\"}");

    assertThatThrownBy(() -> ctx.eventPayload(result, null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("clazz");
  }

  @Test
  void spawnChild_shouldDelegateToChildSpawnerWithCorrectParentIdsAndSequence() {
    FakeChildSpawner fakeSpawner = new FakeChildSpawner();
    DurableContext ctxWithSpawner = new DurableContext(stepCtx, fakeChannel, false, fakeSpawner);

    ChildOutput result =
        ctxWithSpawner.spawnChild(
            ChildWorkflow.class, new ChildInput("tenant-001"), ChildOutput.class);

    assertThat(result.result()).isEqualTo("spawned-0");
    assertThat(fakeSpawner.lastChildWorkflowClass).isEqualTo(ChildWorkflow.class);
    assertThat(fakeSpawner.lastInput).isInstanceOf(ChildInput.class);
    assertThat(((ChildInput) fakeSpawner.lastInput).tenantCode()).isEqualTo("tenant-001");
    assertThat(fakeSpawner.lastOutputClass).isEqualTo(ChildOutput.class);
    assertThat(fakeSpawner.lastParentWorkflowRunId).isEqualTo(TEST_RUN_ID);
    assertThat(fakeSpawner.lastParentTaskRunExternalId).isEqualTo(TEST_TASK_RUN_ID);
    assertThat(fakeSpawner.lastSpawnSequence).isEqualTo(0);
  }

  @Test
  void spawnChild_twice_shouldIncrementSequence() {
    FakeChildSpawner fakeSpawner = new FakeChildSpawner();
    DurableContext ctxWithSpawner = new DurableContext(stepCtx, fakeChannel, false, fakeSpawner);

    ctxWithSpawner.spawnChild(ChildWorkflow.class, new ChildInput("a"), ChildOutput.class);
    int seq1 = fakeSpawner.lastSpawnSequence;

    ctxWithSpawner.spawnChild(ChildWorkflow.class, new ChildInput("b"), ChildOutput.class);
    int seq2 = fakeSpawner.lastSpawnSequence;

    assertThat(seq1).isEqualTo(0);
    assertThat(seq2).isEqualTo(1);
  }

  @Test
  void runMany_shouldDelegateToChildSpawnerWithCorrectParentIds() {
    FakeChildSpawner fakeSpawner = new FakeChildSpawner();
    DurableContext ctxWithSpawner = new DurableContext(stepCtx, fakeChannel, false, fakeSpawner);

    List<ChildInput> inputs = List.of(new ChildInput("tenant-001"), new ChildInput("tenant-002"));
    List<ChildOutput> results =
        ctxWithSpawner.runMany(ChildWorkflow.class, inputs, ChildOutput.class);

    assertThat(results).hasSize(2);
    assertThat(fakeSpawner.lastChildWorkflowClass).isEqualTo(ChildWorkflow.class);
    assertThat(fakeSpawner.lastInputs).isEqualTo(inputs);
    assertThat(fakeSpawner.lastOutputClass).isEqualTo(ChildOutput.class);
    assertThat(fakeSpawner.lastParentWorkflowRunId).isEqualTo(TEST_RUN_ID);
    assertThat(fakeSpawner.lastParentTaskRunExternalId).isEqualTo(TEST_TASK_RUN_ID);
  }

  @Test
  void spawnChild_withoutChildSpawner_shouldThrowHatchetStateException() {
    assertThatThrownBy(
            () -> ctx.spawnChild(ChildWorkflow.class, new ChildInput("a"), ChildOutput.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("durable environment not configured for spawning children");
  }

  @Test
  void runMany_withoutChildSpawner_shouldThrowHatchetStateException() {
    assertThatThrownBy(
            () -> ctx.runMany(ChildWorkflow.class, List.of(new ChildInput("a")), ChildOutput.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("durable environment not configured for spawning children");
  }

  private StepContext newStepContextWithParents(java.util.Map<String, String> parents) {
    Action action = new Action(TEST_ACTION_ID, TEST_RUN_ID, TEST_TASK_RUN_ID, "{}");
    return new StepContext(action, mapper, new java.util.HashMap<>(), parents);
  }

  record SampleInput(String tenantCode, long count) {}

  record ParseIR(String rawText, int tokens) {}

  record UserEvent(int userId, String name) {}

  record ChildInput(String tenantCode) {}

  record ChildOutput(String result) {}

  record EventPayload(String message) {}

  @Workflow(name = "child_workflow", version = "v1")
  static final class ChildWorkflow {
    @Step(actionId = "child:step", order = 1)
    public void step(StepContext ctx) {}
  }

  static final class FakeChildSpawner extends ChildSpawner {
    Class<?> lastChildWorkflowClass;
    Object lastInput;
    List<?> lastInputs;
    Class<?> lastOutputClass;
    String lastParentWorkflowRunId;
    String lastParentTaskRunExternalId;
    int lastSpawnSequence;

    FakeChildSpawner() {
      super();
    }

    @Override
    public <I, O> O spawnChild(
        Class<?> childWorkflowClass,
        I input,
        Class<O> outputClass,
        String parentWorkflowRunId,
        String parentTaskRunExternalId,
        int spawnSequence) {
      this.lastChildWorkflowClass = childWorkflowClass;
      this.lastInput = input;
      this.lastOutputClass = outputClass;
      this.lastParentWorkflowRunId = parentWorkflowRunId;
      this.lastParentTaskRunExternalId = parentTaskRunExternalId;
      this.lastSpawnSequence = spawnSequence;
      @SuppressWarnings("unchecked")
      O result = (O) new ChildOutput("spawned-" + spawnSequence);
      return result;
    }

    @Override
    public <I, O> List<O> runMany(
        Class<?> childWorkflowClass,
        List<I> inputs,
        Class<O> outputClass,
        String parentWorkflowRunId,
        String parentTaskRunExternalId) {
      this.lastChildWorkflowClass = childWorkflowClass;
      this.lastInputs = inputs;
      this.lastOutputClass = outputClass;
      this.lastParentWorkflowRunId = parentWorkflowRunId;
      this.lastParentTaskRunExternalId = parentTaskRunExternalId;
      List<O> results = new ArrayList<>();
      for (int i = 0; i < inputs.size(); i++) {
        @SuppressWarnings("unchecked")
        O result = (O) new ChildOutput("spawned-" + i);
        results.add(result);
      }
      return results;
    }
  }
}
