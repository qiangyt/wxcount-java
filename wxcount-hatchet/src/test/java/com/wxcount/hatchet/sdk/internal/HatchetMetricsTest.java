/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HatchetMetricsTest {

  @Test
  void incrementWorkerLoad_shouldAccumulateCount() {
    MeterRegistry registry = new SimpleMeterRegistry();
    HatchetMetrics metrics = new HatchetMetrics(registry);

    metrics.incrementWorkerLoad();
    metrics.incrementWorkerLoad();
    metrics.incrementWorkerLoad();

    assertThat(metrics.workerLoadCount()).isEqualTo(3.0);
    assertThat(registry.counter(HatchetMetrics.WORKER_LOAD).count()).isEqualTo(3.0);
  }

  @Test
  void incrementRetry_shouldAccumulate() {
    MeterRegistry registry = new SimpleMeterRegistry();
    HatchetMetrics metrics = new HatchetMetrics(registry);

    metrics.incrementRetry();
    metrics.incrementRetry();

    assertThat(metrics.retryCount()).isEqualTo(2.0);
  }

  @Test
  void recordTaskDuration_shouldRecordSamples() {
    MeterRegistry registry = new SimpleMeterRegistry();
    HatchetMetrics metrics = new HatchetMetrics(registry);

    metrics.recordTaskDuration(Duration.ofMillis(100));
    metrics.recordTaskDuration(Duration.ofMillis(200));
    metrics.recordTaskDuration(Duration.ofMillis(300));

    assertThat(registry.timer(HatchetMetrics.TASK_DURATION).count()).isEqualTo(3);
    assertThat(registry.timer(HatchetMetrics.TASK_DURATION).totalTime(TimeUnit.MILLISECONDS))
        .isEqualTo(600.0);
  }

  @Test
  void recordEventloopBlockedTime_shouldRecord() {
    MeterRegistry registry = new SimpleMeterRegistry();
    HatchetMetrics metrics = new HatchetMetrics(registry);

    metrics.recordEventloopBlockedTime(Duration.ofMillis(2));
    metrics.recordEventloopBlockedTime(Duration.ofMillis(3));

    assertThat(registry.timer(HatchetMetrics.EVENTLOOP_BLOCKED_TIME).count()).isEqualTo(2);
    assertThat(registry.timer(HatchetMetrics.EVENTLOOP_BLOCKED_TIME).max(TimeUnit.MILLISECONDS))
        .isLessThan(100.0);
  }

  @Test
  void q8_eventloopBlockedTime_staysLowRegardlessOfTaskDuration() {
    MeterRegistry registry = new SimpleMeterRegistry();
    HatchetMetrics metrics = new HatchetMetrics(registry);

    for (int i = 0; i < 10; i++) {
      metrics.recordEventloopBlockedTime(Duration.ofMillis(1));
      metrics.recordTaskDuration(Duration.ofSeconds(5));
      metrics.incrementWorkerLoad();
    }

    assertThat(registry.timer(HatchetMetrics.EVENTLOOP_BLOCKED_TIME).max(TimeUnit.MILLISECONDS))
        .isLessThan(100.0);
    assertThat(registry.timer(HatchetMetrics.TASK_DURATION).max(TimeUnit.SECONDS)).isEqualTo(5.0);
    assertThat(metrics.workerLoadCount()).isEqualTo(10);
  }

  @Test
  void constructor_nullRegistry_shouldThrow() {
    assertThatThrownBy(() -> new HatchetMetrics(null)).isInstanceOf(HatchetArgumentException.class);
  }
}
