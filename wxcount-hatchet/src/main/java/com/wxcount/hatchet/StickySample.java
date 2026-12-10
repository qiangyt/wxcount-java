/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.StickyStrategy;
import com.wxcount.hatchet.sdk.Workflow;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("devtools")
@Component
@Workflow(name = StickySample.WORKFLOW_NAME, version = "v1.0.0")
@StickyStrategy(StickyStrategy.SOFT)
@Slf4j
public class StickySample {

  public static final String WORKFLOW_NAME = "sample-sticky";

  public static final String ACTION_ID = "sticky-sample:process";

  public static final String STEP_READABLE_ID = "process-step";

  private static final Map<String, ProcessResult> RESULTS = new ConcurrentHashMap<>();

  @Step(actionId = ACTION_ID, order = 1, readableId = STEP_READABLE_ID)
  public ProcessResult process(StepContext ctx) {
    TaskInput input = ctx.input(TaskInput.class);
    String taskId = input.taskId();
    String data = input.data();

    log.info(
        "sticky sample processing: actionId={} runId={} taskId={} data={}",
        ctx.actionId(),
        ctx.runId(),
        taskId,
        data);

    ProcessResult result = new ProcessResult(taskId, data, java.time.Instant.now());
    RESULTS.put(ctx.runId(), result);

    return result;
  }

  public static java.util.Optional<ProcessResult> getResult(String runId) {
    if (runId == null || runId.isBlank()) {
      return java.util.Optional.empty();
    }
    return java.util.Optional.ofNullable(RESULTS.get(runId));
  }

  public static void clearResult(String runId) {
    if (runId != null) {
      RESULTS.remove(runId);
    }
  }

  public record TaskInput(String taskId, String data) {

    public TaskInput {
      if (taskId == null || taskId.isBlank()) {
        throw new com.wxcount.hatchet.sdk.HatchetArgumentException(
            "taskId must not be null or blank");
      }
      if (data == null) {
        data = "";
      }
    }
  }

  public record ProcessResult(String taskId, String data, java.time.Instant executedAt) {}
}
