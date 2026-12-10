/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.Workflow;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("devtools")
@Component
@Workflow(name = RunOptionsSample.WORKFLOW_NAME, version = "v1.0.0")
@Slf4j
public class RunOptionsSample {

  public static final String WORKFLOW_NAME = "sample-run-options";

  public static final String ACTION_ID = "run-options-sample:process";

  public static final String STEP_READABLE_ID = "process-step";

  private static final Map<String, ProcessResult> RESULTS = new ConcurrentHashMap<>();

  @Step(actionId = ACTION_ID, order = 1, readableId = STEP_READABLE_ID)
  public ProcessResult process(StepContext ctx) {
    OptionsInput input = ctx.input(OptionsInput.class);
    int priority = input.priority();
    java.util.List<String> labels = input.labels();
    String data = input.data();

    log.info(
        "run options sample processing: actionId={} runId={} priority={} labels={} data={}",
        ctx.actionId(),
        ctx.runId(),
        priority,
        labels,
        data);

    ProcessResult result = new ProcessResult(priority, labels, Instant.now());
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

  public record OptionsInput(int priority, java.util.List<String> labels, String data) {

    public OptionsInput {
      if (labels == null) {
        labels = java.util.List.of();
      }
      if (data == null) {
        data = "";
      }
      if (priority < 0 || priority > 9) {
        throw new com.wxcount.hatchet.sdk.HatchetArgumentException(
            "priority must be between 0 and 9 but got " + priority);
      }
    }
  }

  public record ProcessResult(int priority, java.util.List<String> labels, Instant executedAt) {}
}
