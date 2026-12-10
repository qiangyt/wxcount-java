/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.Concurrency;
import com.wxcount.hatchet.sdk.ConcurrencyStrategy;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.Workflow;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("devtools")
@Component
@Workflow(
    name = ConcurrencyQueueSample.WORKFLOW_NAME,
    version = ConcurrencyQueueSample.WORKFLOW_VERSION)
@Concurrency(
    maxRuns = 2,
    key = "${input.groupKey}",
    strategy = ConcurrencyStrategy.GROUP_ROUND_ROBIN)
@Slf4j
public class ConcurrencyQueueSample {

  public static final String WORKFLOW_NAME = "sample-concurrency-queue";

  public static final String WORKFLOW_VERSION = "v1.0.0";

  public static final String SLEEP_ACTION_ID = "sample-queue:sleep";

  public static final String SLEEP_READABLE_ID = "sleep";

  @SuppressWarnings("PMD.DoNotUseThreads")
  @Step(actionId = SLEEP_ACTION_ID, order = 1, readableId = SLEEP_READABLE_ID)
  public WorkOutput sleep(StepContext ctx) throws InterruptedException {
    QueueInput input = ctx.input(QueueInput.class);
    long ms = input.sleepMs();
    log.info(
        "concurrency-queue sleep start: actionId={} runId={} groupKey={} sleepMs={}",
        ctx.actionId(),
        ctx.runId(),
        input.groupKey(),
        ms);
    Thread.sleep(ms);
    WorkOutput output = new WorkOutput(input.groupKey(), ms, ctx.runId());
    log.info(
        "concurrency-queue sleep done: actionId={} runId={} groupKey={}",
        ctx.actionId(),
        ctx.runId(),
        input.groupKey());
    return output;
  }

  public record QueueInput(String groupKey, long sleepMs) {

    public QueueInput {
      if (groupKey == null || groupKey.isBlank()) {
        throw new HatchetArgumentException("groupKey must not be null/blank");
      }
      if (sleepMs < 0) {
        sleepMs = 0;
      }
    }
  }

  public record WorkOutput(String groupKey, long sleepMs, String runId) {

    public WorkOutput {
      if (groupKey == null) {
        groupKey = "";
      }
      if (runId == null) {
        runId = "";
      }
    }
  }
}
