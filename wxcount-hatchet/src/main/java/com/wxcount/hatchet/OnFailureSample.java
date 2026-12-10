/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.RetryPolicy;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.Workflow;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("devtools")
@Component
@Workflow(name = OnFailureSample.WORKFLOW_NAME, version = "v1.0.0", onFailureStep = "cleanup")
@Slf4j
public class OnFailureSample {

  public static final String WORKFLOW_NAME = "sample-dag-on-failure";

  public static final String WORKFLOW_VERSION = "v1.0.0";

  public static final String MAIN_ACTION_ID = "sample-dag-on-failure:main";

  public static final String CLEANUP_ACTION_ID = "sample-dag-on-failure:cleanup";

  public static final String MAIN_READABLE_ID = "main";

  public static final String CLEANUP_READABLE_ID = "cleanup";

  private static final Map<String, Boolean> MAIN_ATTEMPTED = new ConcurrentHashMap<>();

  private static final Map<String, Boolean> CLEANUP_RAN = new ConcurrentHashMap<>();

  public static Optional<OnFailureState> getResult(String runId) {
    if (runId == null || runId.isBlank()) {
      return Optional.empty();
    }
    if (!MAIN_ATTEMPTED.containsKey(runId)) {
      return Optional.empty();
    }
    return Optional.of(
        new OnFailureState(
            Boolean.TRUE.equals(MAIN_ATTEMPTED.get(runId)),
            Boolean.TRUE.equals(CLEANUP_RAN.get(runId))));
  }

  public static void clearResult(String runId) {
    if (runId != null) {
      MAIN_ATTEMPTED.remove(runId);
      CLEANUP_RAN.remove(runId);
    }
  }

  @Step(actionId = MAIN_ACTION_ID, order = 1, readableId = MAIN_READABLE_ID)
  @RetryPolicy(maxAttempts = 0)
  public MainOutput main(StepContext ctx) {
    MAIN_ATTEMPTED.put(ctx.runId(), Boolean.TRUE);
    log.info(
        "dag on-failure main attempted (will throw): actionId={} runId={}",
        ctx.actionId(),
        ctx.runId());
    throw new HatchetStateException(
        "on-failure sample: main step simulated failure for runId=" + ctx.runId());
  }

  @Step(actionId = CLEANUP_ACTION_ID, order = 2, readableId = CLEANUP_READABLE_ID)
  public CleanupResult cleanup(StepContext ctx) {
    CLEANUP_RAN.put(ctx.runId(), Boolean.TRUE);
    CleanupResult result = new CleanupResult("cleaned");
    log.info(
        "dag on-failure cleanup done: actionId={} runId={} outcome={}",
        ctx.actionId(),
        ctx.runId(),
        result.outcome());
    return result;
  }

  public record MainOutput(String value) {

    public MainOutput {
      if (value == null) {
        throw new HatchetArgumentException("value must not be null");
      }
    }
  }

  public record CleanupResult(String outcome) {

    public CleanupResult {
      if (outcome == null) {
        throw new HatchetArgumentException("outcome must not be null");
      }
    }
  }

  public record OnFailureState(boolean mainAttempted, boolean cleanupRan) {

    public OnFailureState {

    }
  }
}
