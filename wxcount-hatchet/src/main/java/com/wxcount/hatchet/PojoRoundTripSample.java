/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.SamplePojoTypes.SampleInput;
import com.wxcount.hatchet.sdk.SamplePojoTypes.SampleOutput;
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
@Workflow(name = "sample-pojo-round-trip", version = "v1.0.0")
@Slf4j
public class PojoRoundTripSample {

  public static final String WORKFLOW_NAME = "sample-pojo-round-trip";

  public static final String ACTION_ID = "sample-pojo:round-trip";

  public static final String WORKFLOW_VERSION = "v1.0.0";

  public static final String JOB_NAME = "sample-pojo-job";

  public static final String STEP_READABLE_ID = "round-trip-1";

  public static final String STEP_TIMEOUT = "60s";

  private static final Map<String, SampleOutput> RESULTS = new ConcurrentHashMap<>();

  public static Optional<SampleOutput> getResult(String taskRunExternalId) {
    if (taskRunExternalId == null || taskRunExternalId.isBlank()) {
      return Optional.empty();
    }
    return Optional.ofNullable(RESULTS.get(taskRunExternalId));
  }

  public static void clearResult(String taskRunExternalId) {
    if (taskRunExternalId != null) {
      RESULTS.remove(taskRunExternalId);
    }
  }

  static int cacheSize() {
    return RESULTS.size();
  }

  @Step(actionId = ACTION_ID, order = 1, readableId = STEP_READABLE_ID)
  public void handle(StepContext ctx) {
    SampleInput input = ctx.input(SampleInput.class);
    SampleOutput output = SampleOutput.from(input);
    RESULTS.put(ctx.runId(), output);
    log.info(
        "pojo round-trip processed: actionId={} runId={} tenant={} tagCount={}",
        ctx.actionId(),
        ctx.runId(),
        output.tenantCode(),
        output.tagCount());
  }
}
