/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.EvictionPolicy;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@SuppressWarnings("PMD.GodClass")

public final class DurableEvictionCache {

  private final Clock clock;

  private final Map<String, DurableRunRecord> records;

  public DurableEvictionCache(Clock clock) {
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
    this.records = new ConcurrentHashMap<>();
  }

  public Clock clock() {
    return clock;
  }

  public void registerRun(
      String key,
      String durableTaskExternalId,
      int invocationCount,
      Instant now,
      EvictionPolicy evictionPolicy) {
    Objects.requireNonNull(key, "key must not be null");
    Objects.requireNonNull(durableTaskExternalId, "durableTaskExternalId must not be null");
    Objects.requireNonNull(now, "now must not be null");
    Objects.requireNonNull(evictionPolicy, "evictionPolicy must not be null");
    records.put(
        key,
        new DurableRunRecord(key, durableTaskExternalId, invocationCount, now, evictionPolicy));
  }

  public void unregisterRun(String key) {
    Objects.requireNonNull(key, "key must not be null");
    records.remove(key);
  }

  public Optional<DurableRunRecord> get(String key) {
    Objects.requireNonNull(key, "key must not be null");
    return Optional.ofNullable(records.get(key));
  }

  public Collection<DurableRunRecord> getAllWaiting() {
    List<DurableRunRecord> waiting = new ArrayList<>();
    for (DurableRunRecord record : records.values()) {
      if (record.isWaiting()) {
        waiting.add(record);
      }
    }
    return waiting;
  }

  public Optional<String> findKeyByDurableTaskExternalId(String durableTaskExternalId) {
    Objects.requireNonNull(durableTaskExternalId, "durableTaskExternalId must not be null");
    for (DurableRunRecord record : records.values()) {
      if (durableTaskExternalId.equals(record.durableTaskExternalId())) {
        return Optional.of(record.key());
      }
    }
    return Optional.empty();
  }

  public void markWaiting(String key, Instant now, String waitKind, String resourceId) {
    Objects.requireNonNull(key, "key must not be null");
    Objects.requireNonNull(now, "now must not be null");
    DurableRunRecord record = records.get(key);
    if (record == null) {

      return;
    }
    record.markWaiting(now, waitKind, resourceId);
  }

  public void markActive(String key, Instant now) {
    Objects.requireNonNull(key, "key must not be null");
    Objects.requireNonNull(now, "now must not be null");
    DurableRunRecord record = records.get(key);
    if (record == null) {

      return;
    }
    record.markActive(now);
  }

  public Optional<DurableRunRecord> selectEvictionCandidate(
      Instant now, int durableSlots, int reserveSlots, Duration minWaitForCapacityEviction) {
    Objects.requireNonNull(now, "now must not be null");
    Objects.requireNonNull(
        minWaitForCapacityEviction, "minWaitForCapacityEviction must not be null");

    List<DurableRunRecord> waiting = collectWaitingRecords();
    if (waiting.isEmpty()) {
      return Optional.empty();
    }

    List<DurableRunRecord> ttlEligible = collectTtlEligible(waiting, now);
    if (!ttlEligible.isEmpty()) {
      return Optional.of(pickAndReason(ttlEligible, EvictionCause.TTL_EXCEEDED));
    }

    if (!capacityPressure(durableSlots, reserveSlots, waiting.size())) {
      return Optional.empty();
    }

    List<DurableRunRecord> capacityCandidates =
        collectCapacityCandidates(waiting, now, minWaitForCapacityEviction);
    if (capacityCandidates.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(pickAndReason(capacityCandidates, EvictionCause.CAPACITY_PRESSURE));
  }

  private List<DurableRunRecord> collectWaitingRecords() {
    List<DurableRunRecord> waiting = new ArrayList<>();
    for (DurableRunRecord record : records.values()) {
      if (record.isWaiting()) {
        waiting.add(record);
      }
    }
    return waiting;
  }

  private static List<DurableRunRecord> collectTtlEligible(
      List<DurableRunRecord> waiting, Instant now) {
    List<DurableRunRecord> ttlEligible = new ArrayList<>();
    for (DurableRunRecord record : waiting) {
      Duration ttl = record.evictionPolicy().ttl();
      Instant since = record.waitingSince();
      if (ttl == null || ttl.isZero() || since == null) {
        continue;
      }
      Duration waited = Duration.between(since, now);
      if (!waited.isNegative() && waited.compareTo(ttl) >= 0) {
        ttlEligible.add(record);
      }
    }
    return ttlEligible;
  }

  private static List<DurableRunRecord> collectCapacityCandidates(
      List<DurableRunRecord> waiting, Instant now, Duration minWaitForCapacityEviction) {
    List<DurableRunRecord> candidates = new ArrayList<>();
    for (DurableRunRecord record : waiting) {
      if (!record.evictionPolicy().allowCapacityEviction()) {
        continue;
      }
      Instant since = record.waitingSince();
      if (since == null) {
        continue;
      }
      Duration waited = Duration.between(since, now);
      if (!waited.isNegative() && waited.compareTo(minWaitForCapacityEviction) >= 0) {
        candidates.add(record);
      }
    }
    return candidates;
  }

  private static DurableRunRecord pickAndReason(
      List<DurableRunRecord> candidates, EvictionCause cause) {
    DurableRunRecord chosen = selectByPriorityAndAge(candidates);
    chosen.setEvictionReason(buildEvictionReason(cause, chosen));
    return chosen;
  }

  void markWorkerShutdownReason(DurableRunRecord record) {
    record.setEvictionReason(buildEvictionReason(EvictionCause.WORKER_SHUTDOWN, record));
  }

  private static DurableRunRecord selectByPriorityAndAge(List<DurableRunRecord> candidates) {
    DurableRunRecord best = candidates.get(0);
    for (int i = 1; i < candidates.size(); i++) {
      DurableRunRecord cur = candidates.get(i);
      if (isHigherPriorityThan(cur, best)) {
        best = cur;
      }
    }
    return best;
  }

  private static boolean isHigherPriorityThan(DurableRunRecord a, DurableRunRecord b) {
    int pa = a.evictionPolicy().priority();
    int pb = b.evictionPolicy().priority();
    if (pa != pb) {
      return pa < pb;
    }
    Instant sa = a.waitingSince();
    Instant sb = b.waitingSince();

    return sa != null && sb != null && sa.isBefore(sb);
  }

  private static boolean capacityPressure(int durableSlots, int reserveSlots, int waitingCount) {
    int maxWaiting = durableSlots - reserveSlots;

    return durableSlots > 0 && maxWaiting > 0 && waitingCount >= maxWaiting;
  }

  private static String buildEvictionReason(EvictionCause cause, DurableRunRecord record) {
    String waitDesc;
    String kind = record.waitKind();
    String resourceId = record.waitResourceId();
    if (resourceId != null && !resourceId.isEmpty()) {
      String k = (kind == null || kind.isEmpty()) ? "unknown" : kind;
      waitDesc = k + "(" + resourceId + ")";
    } else if (kind == null || kind.isEmpty()) {
      waitDesc = "unknown";
    } else {
      waitDesc = kind;
    }

    return switch (cause) {
      case TTL_EXCEEDED -> {
        Duration ttl = record.evictionPolicy().ttl();
        String ttlDesc = (ttl != null && !ttl.isZero()) ? " (" + ttl + ")" : "";
        yield "Wait TTL" + ttlDesc + " exceeded while waiting on " + waitDesc;
      }
      case CAPACITY_PRESSURE -> "Worker at capacity while waiting on " + waitDesc;
      case WORKER_SHUTDOWN -> "Worker shutdown while waiting on " + waitDesc;
    };
  }

  private enum EvictionCause {

    TTL_EXCEEDED,

    CAPACITY_PRESSURE,

    WORKER_SHUTDOWN
  }
}
