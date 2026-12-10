/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.DurableContext;
import com.wxcount.hatchet.sdk.DurableTask;
import com.wxcount.hatchet.sdk.Workflow;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("devtools")
@Component
@Workflow(
    name = "eviction-sample",
    version = "v1.0.0",
    evictionTtlSeconds = 5L,
    allowCapacityEviction = true,
    evictionPriority = 0)
@Slf4j
public class EvictionSampleWorkflow {

  public static final String WORKFLOW_NAME = "eviction-sample";

  public static final String WORKFLOW_VERSION = "v1.0.0";

  public static final String WAIT_ACTION_ID = "eviction-sample:wait";

  public static final String WAIT_READABLE_ID = "wait-step";

  public static final long EVICTION_TTL_SECONDS = 5L;

  private static final Duration LONG_WAIT_DURATION = Duration.ofSeconds(40);

  static final Map<String, EvictionProbe> PROBES = new ConcurrentHashMap<>();

  @DurableTask(actionId = WAIT_ACTION_ID, readableId = WAIT_READABLE_ID)
  public EvictionProbe waitStep(DurableContext ctx) {

    String taskExternalId = ctx.taskRunExternalId();
    String runId = ctx.runId();
    PROBES.put(runId, new EvictionProbe(taskExternalId, runId, false));

    ctx.sleepFor(LONG_WAIT_DURATION);

    EvictionProbe completed = new EvictionProbe(taskExternalId, runId, true);
    PROBES.put(runId, completed);
    log.info(
        "eviction-sample wait done: actionId={} runId={} taskExternalId={}",
        ctx.actionId(),
        runId,
        taskExternalId);
    return completed;
  }

  public static Optional<EvictionProbe> getProbe(String runId) {
    if (runId == null || runId.isBlank()) {
      return Optional.empty();
    }
    return Optional.ofNullable(PROBES.get(runId));
  }

  public static void clearProbe(String runId) {
    if (runId != null) {
      PROBES.remove(runId);
    }
  }

  public record EvictionProbe(String taskExternalId, String runId, boolean completed) {

    public EvictionProbe {
      if (taskExternalId == null || taskExternalId.isBlank()) {
        throw new com.wxcount.hatchet.sdk.HatchetArgumentException(
            "taskExternalId must not be null or blank");
      }
      if (runId == null || runId.isBlank()) {
        throw new com.wxcount.hatchet.sdk.HatchetArgumentException(
            "runId must not be null or blank");
      }
    }
  }

  @Profile("devtools")
  @Component
  @Workflow(
      name = NonEvictableWorkflow.WORKFLOW_NAME,
      version = "v1.0.0",
      evictionTtlSeconds = 3600L,
      allowCapacityEviction = false,
      evictionPriority = 0)
  public static final class NonEvictableWorkflow {

    public static final String WORKFLOW_NAME = "eviction-non-evictable";

    public static final String WAIT_ACTION_ID = "eviction-non-evictable:wait";

    public static final String WAIT_READABLE_ID = "wait-step";

    public static final long NON_EVICTABLE_TTL_SECONDS = 3600L;

    private static final Duration LONG_WAIT_DURATION = Duration.ofSeconds(40);

    @DurableTask(actionId = WAIT_ACTION_ID, readableId = WAIT_READABLE_ID)
    public String waitStep(DurableContext ctx) {
      ctx.sleepFor(LONG_WAIT_DURATION);
      log.info(
          "eviction-non-evictable wait done: actionId={} runId={}", ctx.actionId(), ctx.runId());
      return "non-evictable-completed";
    }
  }
}
