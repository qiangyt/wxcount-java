/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.SamplePojoTypes.EnrichedResult;
import com.wxcount.hatchet.sdk.SamplePojoTypes.IrData;
import com.wxcount.hatchet.sdk.SamplePojoTypes.MultiStepInput;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.Workflow;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("devtools")
@Component
@Workflow(name = MultiStepSampleWorkflow.WORKFLOW_NAME, version = "v1.0.0")
@Slf4j
public class MultiStepSampleWorkflow {

  public static final String WORKFLOW_NAME = "sample-multi-step-durable";

  public static final String WORKFLOW_VERSION = "v1.0.0";

  public static final String JOB_NAME = "sample-multi-job";

  public static final String PARSE_ACTION_ID = "sample-multi:parse";

  public static final String ENRICH_ACTION_ID = "sample-multi:enrich";

  public static final String PARSE_STEP_READABLE_ID = "parse-1";

  public static final String ENRICH_STEP_READABLE_ID = "enrich-1";

  public static final String STEP_TIMEOUT = "60s";

  private static final Map<String, IrData> PARSED = new ConcurrentHashMap<>();

  private static final Map<String, EnrichedResult> RESULTS = new ConcurrentHashMap<>();

  public static Optional<EnrichedResult> getResult(String runId) {
    if (runId == null || runId.isBlank()) {
      return Optional.empty();
    }
    return Optional.ofNullable(RESULTS.get(runId));
  }

  public static Optional<IrData> getParsed(String runId) {
    if (runId == null || runId.isBlank()) {
      return Optional.empty();
    }
    return Optional.ofNullable(PARSED.get(runId));
  }

  public static void clearResult(String runId) {
    if (runId != null) {
      RESULTS.remove(runId);
      PARSED.remove(runId);
    }
  }

  static int resultCacheSize() {
    return RESULTS.size();
  }

  @Step(actionId = PARSE_ACTION_ID, order = 1, readableId = PARSE_STEP_READABLE_ID)
  public IrData parse(StepContext ctx) {
    MultiStepInput input = ctx.input(MultiStepInput.class);
    List<String> tokens =
        input.rawText().isBlank()
            ? List.of()
            : Arrays.stream(input.rawText().split("\\s+")).filter(s -> !s.isEmpty()).toList();
    IrData irData = new IrData(input.tenantCode(), tokens, tokens.size(), Instant.now());
    PARSED.put(ctx.runId(), irData);
    log.info(
        "multi-step parse done: actionId={} runId={} tenant={} tokenCount={}",
        ctx.actionId(),
        ctx.runId(),
        irData.tenantCode(),
        irData.tokenCount());
    return irData;
  }

  @Step(
      actionId = ENRICH_ACTION_ID,
      order = 2,
      readableId = ENRICH_STEP_READABLE_ID,
      parents = {PARSE_STEP_READABLE_ID})
  public void enrich(StepContext ctx) {
    IrData irData = ctx.taskOutput(PARSE_STEP_READABLE_ID, IrData.class);
    EnrichedResult result = EnrichedResult.from(irData);
    RESULTS.put(ctx.runId(), result);
    log.info(
        "multi-step enrich done: actionId={} runId={} tenant={} tokenCount={} first={}",
        ctx.actionId(),
        ctx.runId(),
        result.tenantCode(),
        result.tokenCount(),
        result.firstToken());
  }
}
