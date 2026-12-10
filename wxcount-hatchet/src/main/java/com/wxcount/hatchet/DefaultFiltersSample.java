/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.DefaultFilters;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.Workflow;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("devtools")
@Component
@Workflow(name = DefaultFiltersSample.WORKFLOW_NAME, version = "v1.0.0")
@DefaultFilters(expression = "input.tenantCode == 'tenant-filtered'", scope = "workflow")
@Slf4j
public class DefaultFiltersSample {

  public static final String WORKFLOW_NAME = "sample-default-filters";

  public static final String ACTION_ID = "default-filters-sample:process";

  public static final String STEP_READABLE_ID = "process-step";

  private static final Map<String, ProcessResult> RESULTS = new ConcurrentHashMap<>();

  @Step(actionId = ACTION_ID, order = 1, readableId = STEP_READABLE_ID)
  public ProcessResult process(StepContext ctx) {
    FilterInput input = ctx.input(FilterInput.class);
    String tenantCode = input.tenantCode();
    String data = input.data();

    log.info(
        "default filters sample processing: actionId={} runId={} tenantCode={} data={}",
        ctx.actionId(),
        ctx.runId(),
        tenantCode,
        data);

    ProcessResult result = new ProcessResult(tenantCode, data, java.time.Instant.now());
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

  public record FilterInput(String tenantCode, String data) {

    public FilterInput {
      if (tenantCode == null || tenantCode.isBlank()) {
        throw new com.wxcount.hatchet.sdk.HatchetArgumentException(
            "tenantCode must not be null or blank");
      }
      if (data == null) {
        data = "";
      }
    }
  }

  public record ProcessResult(String tenantCode, String data, java.time.Instant executedAt) {}
}
