/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.SkipIf;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.Workflow;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("devtools")
@Component
@SuppressWarnings("PMD.UnnecessaryImport")
@Workflow(name = SkipIfSample.WORKFLOW_NAME, version = "v1.0.0")
@Slf4j
public class SkipIfSample {

  public static final String WORKFLOW_NAME = "sample-dag-skip-if";

  public static final String WORKFLOW_VERSION = "v1.0.0";

  public static final String PRODUCE_ACTION_ID = "sample-dag-skip-if:produce";

  public static final String DOWNSTREAM_ACTION_ID = "sample-dag-skip-if:downstream";

  public static final String PRODUCE_READABLE_ID = "produce";

  public static final String DOWNSTREAM_READABLE_ID = "downstream";

  private static final Map<String, Boolean> PRODUCE_RAN = new ConcurrentHashMap<>();

  private static final Map<String, Boolean> DOWNSTREAM_RAN = new ConcurrentHashMap<>();

  public static Optional<SkipIfState> getResult(String runId) {
    if (runId == null || runId.isBlank()) {
      return Optional.empty();
    }
    if (!PRODUCE_RAN.containsKey(runId)) {
      return Optional.empty();
    }
    return Optional.of(
        new SkipIfState(
            Boolean.TRUE.equals(PRODUCE_RAN.get(runId)),
            Boolean.TRUE.equals(DOWNSTREAM_RAN.get(runId))));
  }

  public static void clearResult(String runId) {
    if (runId != null) {
      PRODUCE_RAN.remove(runId);
      DOWNSTREAM_RAN.remove(runId);
    }
  }

  @Step(actionId = PRODUCE_ACTION_ID, order = 1, readableId = PRODUCE_READABLE_ID)
  public SkipDecision produce(StepContext ctx) {
    PRODUCE_RAN.put(ctx.runId(), Boolean.TRUE);
    SkipDecision decision = new SkipDecision(true);
    log.info(
        "dag skip-if produce done: actionId={} runId={} skip={}",
        ctx.actionId(),
        ctx.runId(),
        decision.skip());
    return decision;
  }

  @Step(
      actionId = DOWNSTREAM_ACTION_ID,
      order = 2,
      parents = {PRODUCE_READABLE_ID},
      readableId = DOWNSTREAM_READABLE_ID)
  @SkipIf(parent = PRODUCE_READABLE_ID, expr = "output.skip == true")
  public DownstreamOutput downstream(StepContext ctx) {
    DOWNSTREAM_RAN.put(ctx.runId(), Boolean.TRUE);
    DownstreamOutput output = new DownstreamOutput("downstream-executed");
    log.info(
        "dag skip-if downstream ran (unexpected under skip): actionId={} runId={}",
        ctx.actionId(),
        ctx.runId());
    return output;
  }

  public record SkipDecision(boolean skip) {

    public SkipDecision {

    }
  }

  public record DownstreamOutput(String marker) {

    public DownstreamOutput {
      if (marker == null) {
        throw new HatchetArgumentException("marker must not be null");
      }
    }
  }

  public record SkipIfState(boolean produceRan, boolean downstreamRan) {

    public SkipIfState {

    }
  }
}
