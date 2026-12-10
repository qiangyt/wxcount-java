/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.EvictionPolicy;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class DurableEvictionManager {

  private final int durableSlots;
  private final CancelLocalRun cancelLocalRun;
  private final RequestEvict requestEvict;
  private final DurableEvictionConfig config;
  private final Clock clock;
  private final DurableEvictionCache cache;

  private ScheduledExecutorService executor;
  private ScheduledFuture<?> schedule;

  public DurableEvictionManager(
      int durableSlots,
      CancelLocalRun cancelLocalRun,
      RequestEvict requestEvict,
      DurableEvictionConfig config,
      Clock clock) {
    this.durableSlots = durableSlots;
    this.cancelLocalRun = Objects.requireNonNull(cancelLocalRun, "cancelLocalRun must not be null");
    this.requestEvict = Objects.requireNonNull(requestEvict, "requestEvict must not be null");
    this.config = Objects.requireNonNull(config, "config must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
    this.cache = new DurableEvictionCache(clock);
  }

  public DurableEvictionCache cache() {
    return cache;
  }

  @SuppressWarnings(
      "PMD.AvoidSynchronizedStatement")

  public boolean isRunning() {
    synchronized (this) {
      return schedule != null;
    }
  }

  @SuppressWarnings(
      "PMD.AvoidSynchronizedStatement")

  public void start() {
    synchronized (this) {
      if (executor != null) {

        return;
      }
      executor =
          Executors.newSingleThreadScheduledExecutor(
              r -> {
                Thread t = Thread.ofVirtual().unstarted(r);
                t.setName("hatchet-durable-eviction");
                t.setDaemon(true);
                return t;
              });
      long initialDelayMs = 0L;
      long periodMs = config.checkInterval().toMillis();
      schedule =
          executor.scheduleAtFixedRate(
              this::tickSafe, initialDelayMs, periodMs, TimeUnit.MILLISECONDS);
      log.info(
          "durable eviction manager started: checkInterval={} durableSlots={}",
          config.checkInterval(),
          durableSlots);
    }
  }

  @SuppressWarnings({
    "PMD.CloseResource",
    "PMD.NullAssignment",
    "PMD.AvoidSynchronizedStatement"
  })

  public void stop() {
    ScheduledFuture<?> currentSchedule;
    ScheduledExecutorService currentExecutor;
    synchronized (this) {
      currentSchedule = schedule;
      currentExecutor = executor;
      schedule = null;
      executor = null;
    }
    if (currentSchedule != null) {
      currentSchedule.cancel(false);
    }
    if (currentExecutor != null) {
      currentExecutor.shutdownNow();
      try {
        if (!currentExecutor.awaitTermination(2, TimeUnit.SECONDS)) {
          log.warn("durable eviction executor did not terminate cleanly");
        }
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
  }

  public void tick() {
    Instant now = clock.instant();
    Set<String> evicted = new HashSet<>();
    while (true) {
      Optional<DurableRunRecord> candidate =
          cache.selectEvictionCandidate(
              now, durableSlots, config.reserveSlots(), config.minWaitForCapacityEviction());
      if (candidate.isEmpty()) {

        return;
      }
      String key = candidate.get().key();

      if (!evicted.add(key)) {
        return;
      }
      Optional<DurableRunRecord> recordOpt = cache.get(key);
      if (recordOpt.isEmpty()) {

        continue;
      }
      try {
        requestEvict.request(key, recordOpt.get());
      } catch (HatchetRpcException e) {

        log.warn(
            "SendEvictionRequest failed for key={}, will retry on next tick: {}",
            key,
            e.getMessage());
        continue;
      }
      evictRun(key);
    }
  }

  @SuppressWarnings(
      "PMD.AvoidCatchingThrowable")

  private void tickSafe() {
    try {
      tick();
    } catch (Throwable t) {

      log.error("durable eviction tick failed (will retry on next schedule)", t);
    }
  }

  public void handleServerEviction(String durableTaskExternalId, int invocationCount) {
    Optional<String> keyOpt = cache.findKeyByDurableTaskExternalId(durableTaskExternalId);
    if (keyOpt.isEmpty()) {

      return;
    }
    String key = keyOpt.get();
    Optional<DurableRunRecord> recordOpt = cache.get(key);
    if (recordOpt.isEmpty()) {

      return;
    }
    if (recordOpt.get().invocationCount() != invocationCount) {

      return;
    }
    evictRun(key);
  }

  public int evictAllWaiting() {

    stop();
    Collection<DurableRunRecord> waiting = cache.getAllWaiting();
    int evicted = 0;
    for (DurableRunRecord record : waiting) {
      String key = record.key();

      cache.markWorkerShutdownReason(record);
      try {
        requestEvict.request(key, record);
      } catch (HatchetRpcException e) {

        log.warn(
            "SendEvictionRequest failed during shutdown for key={}, evicting locally anyway: {}",
            key,
            e.getMessage());
      }
      evictRun(key);
      evicted++;
    }
    return evicted;
  }

  private void evictRun(String key) {
    cancelLocalRun.cancel(key);
    cache.unregisterRun(key);
  }

  public void registerRun(
      String key,
      String durableTaskExternalId,
      int invocationCount,
      EvictionPolicy evictionPolicy) {
    cache.registerRun(key, durableTaskExternalId, invocationCount, clock.instant(), evictionPolicy);
  }

  public void unregisterRun(String key) {
    cache.unregisterRun(key);
  }

  public void markWaiting(String key, String waitKind, String resourceId) {
    cache.markWaiting(key, clock.instant(), waitKind, resourceId);
  }

  public void markActive(String key) {
    cache.markActive(key, clock.instant());
  }
}
