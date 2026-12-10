/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.DurableContext;
import com.wxcount.hatchet.sdk.DurableTask;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.WaitResult;
import com.wxcount.hatchet.sdk.Workflow;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("devtools")
@Component
@Workflow(name = "durable-task-sample", version = "v1.0.0")
@Slf4j
public class DurableTaskSample {

  public static final String WORKFLOW_NAME = "durable-task-sample";

  public static final String WORKFLOW_VERSION = "v1.0.0";

  public static final String SLEEP_ACTION_ID = "durable-sample:sleep";

  public static final String OR_ACTION_ID = "durable-sample:or";

  public static final String SPAWN_ACTION_ID = "durable-sample:spawn";

  public static final String SLEEP_READABLE_ID = "sleep-step";

  public static final String OR_READABLE_ID = "or-step";

  public static final String SPAWN_READABLE_ID = "spawn-step";

  public static final String CHILD_WORKFLOW_NAME = "durable-sample-child";

  public static final String CHILD_ACTION_ID = "durable-sample-child:task";

  public static final String CHILD_READABLE_ID = "child-task";

  private static final Duration DEFAULT_SLEEP_DURATION = Duration.ofSeconds(5);

  private static final Duration OR_TIMEOUT_DURATION = Duration.ofSeconds(30);

  private static final String EVENT_KEY = "durable-sample:go";

  private static final Map<String, SpawnResult> RESULTS = new ConcurrentHashMap<>();

  @DurableTask(actionId = SLEEP_ACTION_ID, readableId = SLEEP_READABLE_ID)
  public SleepResult sleepStep(DurableContext ctx) {
    ctx.sleepFor(DEFAULT_SLEEP_DURATION);

    Instant awakeAt = Instant.now();
    log.info(
        "durable sleep done: actionId={} runId={} awakeAt={}",
        ctx.actionId(),
        ctx.runId(),
        awakeAt);
    return new SleepResult(awakeAt);
  }

  @DurableTask(
      actionId = OR_ACTION_ID,
      parents = {SLEEP_READABLE_ID},
      readableId = OR_READABLE_ID)
  public OrResult orStep(DurableContext ctx) {
    SleepResult sleepResult = ctx.parentOutput(SleepResult.class);
    WaitResult result = ctx.or().sleepFor(OR_TIMEOUT_DURATION).or().waitForEvent(EVENT_KEY).join();

    if (result.type() == WaitResult.Type.EVENT) {

      EventPayload payload = ctx.eventPayload(result, EventPayload.class);

      log.info(
          "durable or-group resolved by event: actionId={} runId={} eventKey={} sleepAwakeAt={}",
          ctx.actionId(),
          ctx.runId(),
          EVENT_KEY,
          sleepResult.awakeAt());
      return new OrResult(OrResultType.EVENT, payload.message());
    }

    log.info(
        "durable or-group resolved by sleep timeout: actionId={} runId={} sleepAwakeAt={}",
        ctx.actionId(),
        ctx.runId(),
        sleepResult.awakeAt());
    return new OrResult(OrResultType.SLEEP, "");
  }

  @DurableTask(
      actionId = SPAWN_ACTION_ID,
      parents = {OR_READABLE_ID},
      readableId = SPAWN_READABLE_ID)
  public SpawnResult spawnStep(DurableContext ctx) {

    OrResult orResult = ctx.taskOutput(OR_READABLE_ID, OrResult.class);
    DurableSampleInput input = ctx.input(DurableSampleInput.class);

    ChildOutput singleChildOutput =
        ctx.spawnChild(ChildWorkflow.class, new ChildInput(-1), ChildOutput.class);

    int childCount = input.childCount();
    List<ChildOutput> childOutputs;
    if (childCount <= 0) {
      childOutputs = List.of();
    } else {
      List<ChildInput> childInputs = new ArrayList<>(childCount);
      for (int i = 0; i < childCount; i++) {
        childInputs.add(new ChildInput(i));
      }
      childOutputs = ctx.runMany(ChildWorkflow.class, childInputs, ChildOutput.class);
    }

    String triggerMessage = orResult != null ? orResult.message() : "";
    SpawnResult result = new SpawnResult(singleChildOutput, childOutputs, triggerMessage);

    RESULTS.put(ctx.runId(), result);

    log.info(
        "durable spawn done: actionId={} runId={} childCount={} results={}",
        ctx.actionId(),
        ctx.runId(),
        childCount,
        childOutputs.size());

    return result;
  }

  public static Optional<SpawnResult> getResult(String runId) {
    if (runId == null || runId.isBlank()) {
      return Optional.empty();
    }
    return Optional.ofNullable(RESULTS.get(runId));
  }

  public static void clearResult(String runId) {
    if (runId != null) {
      RESULTS.remove(runId);
    }
  }

  public record DurableSampleInput(int childCount) {

    private static final int MAX_CHILD_COUNT = 50;

    public DurableSampleInput {
      if (childCount < 0) {
        throw new com.wxcount.hatchet.sdk.HatchetArgumentException(
            "childCount must be >= 0 but got " + childCount);
      }
      if (childCount > MAX_CHILD_COUNT) {
        throw new com.wxcount.hatchet.sdk.HatchetArgumentException(
            "childCount must be <= "
                + MAX_CHILD_COUNT
                + " but got "
                + childCount
                + " (unbounded runMany fan-out would exhaust the engine; sample cap "
                + MAX_CHILD_COUNT
                + ")");
      }
    }
  }

  public record SleepResult(Instant awakeAt) {

    public SleepResult {
      if (awakeAt == null) {
        awakeAt = Instant.EPOCH;
      }
    }
  }

  public record EventPayload(String message) {

    public EventPayload {
      if (message == null) {
        message = "";
      }
    }
  }

  public enum OrResultType {

    SLEEP,

    EVENT
  }

  public record OrResult(OrResultType type, String message) {

    public OrResult {
      if (type == null) {
        type = OrResultType.SLEEP;
      }
      if (message == null) {
        message = "";
      }
    }
  }

  public record ChildInput(int index) {}

  public record ChildOutput(String value) {

    public ChildOutput {
      if (value == null) {
        value = "";
      }
    }
  }

  public record SpawnResult(
      ChildOutput singleChildResult, List<ChildOutput> childResults, String triggerMessage) {

    public SpawnResult {
      if (singleChildResult == null) {
        singleChildResult = new ChildOutput("");
      }
      childResults = childResults == null ? List.of() : List.copyOf(childResults);
      if (triggerMessage == null) {
        triggerMessage = "";
      }
    }
  }

  @Profile("devtools")
  @Component
  @Workflow(name = CHILD_WORKFLOW_NAME, version = "v1.0.0")
  public static final class ChildWorkflow {

    @Step(actionId = CHILD_ACTION_ID, order = 1, readableId = CHILD_READABLE_ID)
    public ChildOutput childTask(StepContext ctx) {
      ChildInput input = ctx.input(ChildInput.class);
      return new ChildOutput("processed-" + input.index());
    }
  }
}
