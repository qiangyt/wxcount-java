/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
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
@Workflow(name = ContextApiSample.WORKFLOW_NAME, version = "v1.0.0")
@Slf4j
public class ContextApiSample {

  public static final String WORKFLOW_NAME = "sample-context-api";

  public static final String ACTION_ID = "context-api-sample:process";

  public static final String STEP_READABLE_ID = "process-step";

  private static final Map<String, ProcessResult> RESULTS = new ConcurrentHashMap<>();

  @Step(actionId = ACTION_ID, order = 1, readableId = STEP_READABLE_ID)
  public ProcessResult process(StepContext ctx) {
    ContextInput input = ctx.input(ContextInput.class);
    Duration initialTimeout = input.initialTimeout();
    Duration refreshBeforeDeadline = input.refreshBeforeDeadline();

    Duration newTimeout = initialTimeout.minus(refreshBeforeDeadline);
    if (newTimeout.isNegative()) {
      newTimeout = Duration.ofSeconds(1);
    }

    log.info(
        "context api sample processing: actionId={} runId={} initialTimeout={} refreshBeforeDeadline={}",
        ctx.actionId(),
        ctx.runId(),
        initialTimeout,
        refreshBeforeDeadline);

    ctx.refreshTimeout(newTimeout);

    log.info(
        "context api sample refreshed timeout: actionId={} runId={} newTimeout={}",
        ctx.actionId(),
        ctx.runId(),
        newTimeout);

    ProcessResult result = new ProcessResult(initialTimeout, newTimeout, Instant.now());
    RESULTS.put(ctx.runId(), result);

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

  public record ContextInput(Duration initialTimeout, Duration refreshBeforeDeadline) {

    public ContextInput {
      if (initialTimeout == null || initialTimeout.isNegative() || initialTimeout.isZero()) {
        throw new com.wxcount.hatchet.sdk.HatchetArgumentException(
            "initialTimeout must be positive but got " + initialTimeout);
      }
      if (refreshBeforeDeadline == null || refreshBeforeDeadline.isNegative()) {
        throw new com.wxcount.hatchet.sdk.HatchetArgumentException(
            "refreshBeforeDeadline must be non-negative but got " + refreshBeforeDeadline);
      }
    }
  }

  public record ProcessResult(
      Duration initialTimeout, Duration refreshedTimeout, Instant executedAt) {}
}
