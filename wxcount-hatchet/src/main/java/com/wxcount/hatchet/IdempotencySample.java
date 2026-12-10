/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.Idempotency;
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
@Workflow(name = IdempotencySample.WORKFLOW_NAME, version = "v1.0.0")
@Idempotency(key = "${input.tenantCode}")
@Slf4j
public class IdempotencySample {

  public static final String WORKFLOW_NAME = "sample-idempotency";

  public static final String ACTION_ID = "idempotency-sample:process";

  public static final String STEP_READABLE_ID = "process-step";

  private static final Map<String, ProcessResult> RESULTS = new ConcurrentHashMap<>();

  @Step(actionId = ACTION_ID, order = 1, readableId = STEP_READABLE_ID)
  public ProcessResult process(StepContext ctx) {
    TenantInput input = ctx.input(TenantInput.class);
    String tenantCode = input.tenantCode();
    String message = input.message();

    log.info(
        "idempotency sample processing: actionId={} runId={} tenantCode={} message={}",
        ctx.actionId(),
        ctx.runId(),
        tenantCode,
        message);

    ProcessResult result = new ProcessResult(tenantCode, message, java.time.Instant.now());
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

  public record TenantInput(String tenantCode, String message) {

    public TenantInput {
      if (tenantCode == null || tenantCode.isBlank()) {
        throw new com.wxcount.hatchet.sdk.HatchetArgumentException(
            "tenantCode must not be null or blank");
      }
      if (message == null) {
        message = "";
      }
    }
  }

  public record ProcessResult(String tenantCode, String message, java.time.Instant executedAt) {}
}
