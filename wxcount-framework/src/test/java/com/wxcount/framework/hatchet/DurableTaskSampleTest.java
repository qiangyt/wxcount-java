package com.wxcount.framework.hatchet;

import com.wxcount.framework.hatchet.sdk.Action;
import com.wxcount.framework.hatchet.sdk.ChildSpawner;
import com.wxcount.framework.hatchet.sdk.DurableContext;
import com.wxcount.framework.hatchet.sdk.FakeDurableWaitChannel;
import com.wxcount.framework.hatchet.sdk.HatchetArgumentException;
import com.wxcount.framework.hatchet.sdk.PojoStructMapper;
import com.wxcount.framework.hatchet.sdk.StepContext;
import com.wxcount.framework.hatchet.sdk.StepDefinition;
import com.wxcount.framework.hatchet.sdk.WaitCondition;
import com.wxcount.framework.hatchet.sdk.WaitResult;
import com.wxcount.framework.hatchet.sdk.WorkflowBuilder;
import com.wxcount.framework.hatchet.sdk.WorkflowDefinition;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DurableTaskSampleTest {

  private static final String TEST_RUN_ID = "run-dur-sample-001";
  private static final String TEST_TASK_RUN_ID = "task-run-dur-sample-001";
  private static final int CHILD_COUNT = 3;

  private final PojoStructMapper mapper = new PojoStructMapper();
  private FakeDurableWaitChannel fakeChannel;
  private FakeChildSpawner fakeSpawner;

  @BeforeEach
  void setUp() {
    fakeChannel = new FakeDurableWaitChannel();
    fakeSpawner = new FakeChildSpawner();
  }

  @Test
  void from_durableTaskSample_shouldProduceCorrectDurableDefinition() {
    WorkflowDefinition def = WorkflowBuilder.from(DurableTaskSample.class);

    assertThat(def.name()).isEqualTo(DurableTaskSample.WORKFLOW_NAME);
    assertThat(def.version()).isEqualTo(DurableTaskSample.WORKFLOW_VERSION);
    assertThat(def.kind()).isEqualTo("DURABLE");

    List<StepDefinition> steps = def.steps();
    assertThat(steps).hasSize(3);
    assertThat(steps).allMatch(StepDefinition::durable, "all steps should be durable");

    assertThat(steps)
        .extracting(StepDefinition::readableId)
        .containsExactlyInAnyOrder(
            DurableTaskSample.OR_READABLE_ID,
            DurableTaskSample.SLEEP_READABLE_ID,
            DurableTaskSample.SPAWN_READABLE_ID);

    StepDefinition orStep = findStepByReadableId(steps, DurableTaskSample.OR_READABLE_ID);
    StepDefinition sleepStep = findStepByReadableId(steps, DurableTaskSample.SLEEP_READABLE_ID);
    StepDefinition spawnStep = findStepByReadableId(steps, DurableTaskSample.SPAWN_READABLE_ID);

    assertThat(sleepStep.parents()).isEmpty();
    assertThat(orStep.parents()).containsExactly(DurableTaskSample.SLEEP_READABLE_ID);
    assertThat(spawnStep.parents()).containsExactly(DurableTaskSample.OR_READABLE_ID);

    assertThat(sleepStep.actionId()).isEqualTo(DurableTaskSample.SLEEP_ACTION_ID);
    assertThat(orStep.actionId()).isEqualTo(DurableTaskSample.OR_ACTION_ID);
    assertThat(spawnStep.actionId()).isEqualTo(DurableTaskSample.SPAWN_ACTION_ID);
  }

  @Test
  void readableIds_shouldMatchEngineNamingRule() {
    WorkflowDefinition def = WorkflowBuilder.from(DurableTaskSample.class);

    String regex = "^[a-zA-Z0-9._-]+$";
    for (StepDefinition step : def.steps()) {
      assertThat(step.readableId()).matches(regex);

    }
  }

  @Test
  void childWorkflow_shouldHaveCorrectStructure() {
    WorkflowDefinition childDef = WorkflowBuilder.from(DurableTaskSample.ChildWorkflow.class);

    assertThat(childDef.name()).isEqualTo(DurableTaskSample.CHILD_WORKFLOW_NAME);
    assertThat(childDef.version()).isEqualTo(DurableTaskSample.WORKFLOW_VERSION);
    assertThat(childDef.steps()).hasSize(1);
    assertThat(childDef.steps().get(0).actionId()).isEqualTo(DurableTaskSample.CHILD_ACTION_ID);
    assertThat(childDef.steps().get(0).readableId()).matches("^[a-zA-Z0-9._-]+$");
  }

  @Test
  void annotations_shouldHaveProfileAndComponent() {
    Profile profile = DurableTaskSample.class.getAnnotation(Profile.class);
    Component component = DurableTaskSample.class.getAnnotation(Component.class);

    assertThat(profile).isNotNull();
    assertThat(profile.value()).containsExactly("devtools");
    assertThat(component).isNotNull();
  }

  @Test
  void input_negativeChildCount_shouldThrow() {
    assertThatThrownBy(() -> new DurableTaskSample.DurableSampleInput(-1))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining(">= 0");
  }

  @Test
  void input_childCountOverMax_shouldThrow() {
    assertThatThrownBy(() -> new DurableTaskSample.DurableSampleInput(51))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("<= 50");
  }

  @Test
  void sleepStep_shouldCallSleepForWithCorrectDuration() {
    DurableContext ctx = newDurableContext();
    DurableTaskSample sample = new DurableTaskSample();

    Instant before = Instant.now();
    DurableTaskSample.SleepResult result = sample.sleepStep(ctx);
    Instant after = Instant.now();

    assertThat(fakeChannel.lastConditions).hasSize(1);
    WaitCondition condition = fakeChannel.lastConditions.get(0);
    assertThat(condition.type()).isEqualTo(WaitCondition.Type.SLEEP);
    assertThat(condition.deadline()).isAfterOrEqualTo(before.plus(Duration.ofSeconds(5)));
    assertThat(condition.deadline())
        .isBeforeOrEqualTo(after.plus(Duration.ofSeconds(5)).plusSeconds(1));

    assertThat(result).isNotNull();
    assertThat(result.awakeAt()).isAfterOrEqualTo(before);
  }

  @Test
  void orStep_whenEventFirst_shouldReturnEventTypeAndMessage() {
    fakeChannel.nextResult = WaitResult.event("durable-sample:go", "{\"message\":\"hello\"}");
    DurableContext ctx =
        newDurableContextWithParentOutput(
            DurableTaskSample.SLEEP_READABLE_ID, new DurableTaskSample.SleepResult(Instant.now()));
    DurableTaskSample sample = new DurableTaskSample();

    DurableTaskSample.OrResult result = sample.orStep(ctx);

    assertThat(fakeChannel.lastConditions).hasSize(2);
    WaitCondition sleepCondition = fakeChannel.lastConditions.get(0);
    WaitCondition eventCondition = fakeChannel.lastConditions.get(1);
    assertThat(sleepCondition.type()).isEqualTo(WaitCondition.Type.SLEEP);
    assertThat(eventCondition.type()).isEqualTo(WaitCondition.Type.EVENT);
    assertThat(eventCondition.eventKey()).isEqualTo("durable-sample:go");

    assertThat(result).isNotNull();
    assertThat(result.type()).isEqualTo(DurableTaskSample.OrResultType.EVENT);
    assertThat(result.message()).isEqualTo("hello");
  }

  @Test
  void orStep_whenSleepFirst_shouldReturnSleepTypeAndEmptyMessage() {
    fakeChannel.nextResult = WaitResult.sleep();
    DurableContext ctx =
        newDurableContextWithParentOutput(
            DurableTaskSample.SLEEP_READABLE_ID, new DurableTaskSample.SleepResult(Instant.now()));
    DurableTaskSample sample = new DurableTaskSample();

    DurableTaskSample.OrResult result = sample.orStep(ctx);

    assertThat(fakeChannel.lastConditions).hasSize(2);
    assertThat(result).isNotNull();
    assertThat(result.type()).isEqualTo(DurableTaskSample.OrResultType.SLEEP);
    assertThat(result.message()).isEmpty();
  }

  @Test
  void spawnStep_shouldCallSpawnChildThenRunManyWithCorrectParams() {
    DurableContext ctx =
        newDurableContextWithSpawnerAndParentOutput(
            DurableTaskSample.OR_READABLE_ID,
            new DurableTaskSample.OrResult(DurableTaskSample.OrResultType.EVENT, "triggered"));
    DurableTaskSample sample = new DurableTaskSample();

    DurableTaskSample.SpawnResult result = sample.spawnStep(ctx);

    assertThat(fakeSpawner.lastChildWorkflowClass).isEqualTo(DurableTaskSample.ChildWorkflow.class);
    assertThat(fakeSpawner.lastSpawnSequence).isEqualTo(0);
    assertThat(fakeSpawner.lastOutputClass).isEqualTo(DurableTaskSample.ChildOutput.class);
    assertThat(fakeSpawner.lastParentWorkflowRunId).isEqualTo(TEST_RUN_ID);
    assertThat(fakeSpawner.lastParentTaskRunExternalId).isEqualTo(TEST_TASK_RUN_ID);

    assertThat(fakeSpawner.lastInputs).hasSize(CHILD_COUNT);
    assertThat(fakeSpawner.lastOutputClass).isEqualTo(DurableTaskSample.ChildOutput.class);

    assertThat(result).isNotNull();
    assertThat(result.singleChildResult()).isNotNull();
    assertThat(result.singleChildResult().value()).isEqualTo("spawned-0");
    assertThat(result.childResults()).hasSize(CHILD_COUNT);
    assertThat(result.childResults())
        .extracting(DurableTaskSample.ChildOutput::value)
        .containsExactly("spawned-0", "spawned-1", "spawned-2");
  }

  @Test
  void spawnStep_withZeroChildCount_shouldReturnEmptyRunManyButStillSpawnSingle() {
    DurableContext ctx =
        newDurableContextWithSpawnerAndParentOutput(
            DurableTaskSample.OR_READABLE_ID,
            new DurableTaskSample.OrResult(DurableTaskSample.OrResultType.EVENT, "triggered"),
            0);
    DurableTaskSample sample = new DurableTaskSample();

    DurableTaskSample.SpawnResult result = sample.spawnStep(ctx);

    assertThat(fakeSpawner.lastSpawnSequence).isEqualTo(0);

    assertThat(fakeSpawner.lastInputs).isNull();
    assertThat(result.childResults()).isEmpty();
    assertThat(result.singleChildResult()).isNotNull();
  }

  @Test
  void crossStepDataFlow_sleepResultShouldFeedOrStep() {
    fakeChannel.nextResult = WaitResult.event("durable-sample:go", "{\"message\":\"go-go\"}");
    DurableContext ctx =
        newDurableContextWithParentOutput(
            DurableTaskSample.SLEEP_READABLE_ID,
            new DurableTaskSample.SleepResult(Instant.parse("2026-07-18T10:00:00Z")));
    DurableTaskSample sample = new DurableTaskSample();

    DurableTaskSample.OrResult orResult = sample.orStep(ctx);

    assertThat(orResult).isNotNull();
    assertThat(orResult.message()).isEqualTo("go-go");
  }

  @Test
  void crossStepDataFlow_orResultShouldFeedSpawnStep() {
    DurableContext ctx =
        newDurableContextWithSpawnerAndParentOutput(
            DurableTaskSample.OR_READABLE_ID,
            new DurableTaskSample.OrResult(DurableTaskSample.OrResultType.EVENT, "event-driven"));
    DurableTaskSample sample = new DurableTaskSample();

    DurableTaskSample.SpawnResult spawnResult = sample.spawnStep(ctx);

    assertThat(spawnResult).isNotNull();
    assertThat(spawnResult.childResults()).hasSize(CHILD_COUNT);
    assertThat(spawnResult.triggerMessage()).isEqualTo("event-driven");
  }

  @Test
  void getResult_afterSpawnStep_shouldReturnCachedResult() {
    DurableContext ctx =
        newDurableContextWithSpawnerAndParentOutput(
            DurableTaskSample.OR_READABLE_ID,
            new DurableTaskSample.OrResult(DurableTaskSample.OrResultType.SLEEP, ""));
    DurableTaskSample sample = new DurableTaskSample();

    DurableTaskSample.SpawnResult result = sample.spawnStep(ctx);

    Optional<DurableTaskSample.SpawnResult> cached = DurableTaskSample.getResult(TEST_RUN_ID);
    assertThat(cached).isPresent();
    assertThat(cached.get().singleChildResult()).isEqualTo(result.singleChildResult());
    assertThat(cached.get().childResults()).isEqualTo(result.childResults());

    DurableTaskSample.clearResult(TEST_RUN_ID);
    assertThat(DurableTaskSample.getResult(TEST_RUN_ID)).isEmpty();
  }

  @Test
  void getResult_withNullOrBlankRunId_shouldReturnEmpty() {
    assertThat(DurableTaskSample.getResult(null)).isEmpty();
    assertThat(DurableTaskSample.getResult("")).isEmpty();
    assertThat(DurableTaskSample.getResult("   ")).isEmpty();
  }

  private static StepDefinition findStepByReadableId(
      List<StepDefinition> steps, String readableId) {
    return steps.stream()
        .filter(s -> s.readableId().equals(readableId))
        .findFirst()
        .orElseThrow(() -> new AssertionError("step not found: " + readableId));
  }

  private DurableContext newDurableContext() {
    String payload = "{\"childCount\":" + CHILD_COUNT + "}";
    Action action = new Action("test:action", TEST_RUN_ID, TEST_TASK_RUN_ID, payload);
    StepContext stepCtx = new StepContext(action, mapper, Map.of(), Map.of());
    return new DurableContext(stepCtx, fakeChannel, false);
  }

  private DurableContext newDurableContextWithParentOutput(
      String parentReadableId, Object parentOutput) {
    String payload = "{\"childCount\":" + CHILD_COUNT + "}";
    Action action = new Action("test:action", TEST_RUN_ID, TEST_TASK_RUN_ID, payload);
    String parentJson = mapper.toJson(parentOutput);
    StepContext stepCtx =
        new StepContext(action, mapper, Map.of(), Map.of(parentReadableId, parentJson));
    return new DurableContext(stepCtx, fakeChannel, false);
  }

  private DurableContext newDurableContextWithSpawnerAndParentOutput(
      String parentReadableId, Object parentOutput) {
    return newDurableContextWithSpawnerAndParentOutput(parentReadableId, parentOutput, CHILD_COUNT);
  }

  private DurableContext newDurableContextWithSpawnerAndParentOutput(
      String parentReadableId, Object parentOutput, int childCount) {
    String payload = "{\"childCount\":" + childCount + "}";
    Action action = new Action("test:action", TEST_RUN_ID, TEST_TASK_RUN_ID, payload);
    String parentJson = mapper.toJson(parentOutput);
    StepContext stepCtx =
        new StepContext(action, mapper, Map.of(), Map.of(parentReadableId, parentJson));
    return new DurableContext(stepCtx, fakeChannel, false, fakeSpawner);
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
      O result = (O) new DurableTaskSample.ChildOutput("spawned-" + spawnSequence);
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
        O result = (O) new DurableTaskSample.ChildOutput("spawned-" + i);
        results.add(result);
      }
      return results;
    }
  }
}
