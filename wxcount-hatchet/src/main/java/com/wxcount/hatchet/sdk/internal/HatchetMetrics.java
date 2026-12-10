/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;

public final class HatchetMetrics {

  public static final String WORKER_LOAD = "hatchet.worker.load";

  public static final String TASK_DURATION = "hatchet.task.duration";

  public static final String RETRY_COUNT = "hatchet.retry.count";

  public static final String EVENTLOOP_BLOCKED_TIME = "hatchet.eventloop.blocked.time";

  private final MeterRegistry registry;

  public HatchetMetrics(MeterRegistry registry) {
    if (registry == null) {
      throw new HatchetArgumentException("registry must not be null");
    }
    this.registry = registry;

    registry.counter(WORKER_LOAD);
    registry.counter(RETRY_COUNT);
    Timer.builder(TASK_DURATION)
        .description("Hatchet worker task execution duration")
        .register(registry);
    Timer.builder(EVENTLOOP_BLOCKED_TIME)
        .description("Time from receiving a task on the stream to dispatching it to a vthread")
        .register(registry);
  }

  public void incrementWorkerLoad() {
    registry.counter(WORKER_LOAD).increment();
  }

  public void recordTaskDuration(Duration duration) {
    Timer.builder(TASK_DURATION)
        .description("Hatchet worker task execution duration")
        .register(registry)
        .record(duration);
  }

  public void incrementRetry() {
    registry.counter(RETRY_COUNT).increment();
  }

  public void recordEventloopBlockedTime(Duration duration) {
    Timer.builder(EVENTLOOP_BLOCKED_TIME)
        .description("Time from receiving a task on the stream to dispatching it to a vthread")
        .register(registry)
        .record(duration);
  }

  public double workerLoadCount() {
    return registry.counter(WORKER_LOAD).count();
  }

  public double retryCount() {
    return registry.counter(RETRY_COUNT).count();
  }
}
