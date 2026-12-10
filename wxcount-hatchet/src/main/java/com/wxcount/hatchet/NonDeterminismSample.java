/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.DurableContext;
import com.wxcount.hatchet.sdk.DurableTask;
import com.wxcount.hatchet.sdk.Workflow;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("devtools")
@Component
@Workflow(name = NonDeterminismSample.WORKFLOW_NAME, version = "v1.0.0")
@Slf4j
public class NonDeterminismSample {

  public static final String WORKFLOW_NAME = "sample-non-determinism";

  public static final String ACTION_ID = "non-determinism-sample:process";

  public static final String STEP_READABLE_ID = "process-step";

  private static final Duration SLEEP_DURATION = Duration.ofSeconds(1);

  private static final Map<String, ProcessResult> RESULTS = new ConcurrentHashMap<>();

  @DurableTask(actionId = ACTION_ID, readableId = STEP_READABLE_ID)
  public ProcessResult process(DurableContext ctx) {
    NonDeterminismInput input = ctx.input(NonDeterminismInput.class);
    boolean shouldSleep = input.shouldSleep();
    Duration sleepDuration = null;

    if (shouldSleep) {

      ctx.sleepFor(SLEEP_DURATION);
      sleepDuration = SLEEP_DURATION;
      log.info(
          "non-determinism sample sleeping: actionId={} runId={} duration={}",
          ctx.actionId(),
          ctx.runId(),
          sleepDuration);
    } else {
      log.info(
          "non-determinism sample skipping sleep: actionId={} runId={}",
          ctx.actionId(),
          ctx.runId());
    }

    ProcessResult result = new ProcessResult(shouldSleep, sleepDuration, Instant.now());
    RESULTS.put(ctx.runId(), result);

    log.info(
        "non-determinism sample done: actionId={} runId={} shouldSleep={}",
        ctx.actionId(),
        ctx.runId(),
        shouldSleep);

    return result;
  }

  public static Optional<ProcessResult> getResult(String runId) {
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

  public record NonDeterminismInput(boolean shouldSleep) {}

  public record ProcessResult(boolean shouldSleep, Duration sleepDuration, Instant executedAt) {}
}
