/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.EvictionPolicy;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class DurableEvictionManagerTest {

  private static final Instant BASE_TIME = Instant.parse("2026-08-01T00:00:00Z");

  private static final Duration TTL = Duration.ofMinutes(5);

  private static final EvictionPolicy DEFAULT_POLICY =
      EvictionPolicy.builder().ttl(TTL).allowCapacityEviction(true).priority(0).build();

  private static final int DURABLE_SLOTS = 10;

  private MutableFixedClock clock;

  @BeforeEach
  void setUp() {
    clock = new MutableFixedClock(BASE_TIME);
  }

  private static DurableEvictionManager newManager(
      CancelLocalRun cancelLocal, RequestEvict requestEvict) {
    return new DurableEvictionManager(
        DURABLE_SLOTS,
        cancelLocal,
        requestEvict,
        DurableEvictionConfig.defaults(),
        Clock.fixed(BASE_TIME, ZoneOffset.UTC));
  }

  private static DurableEvictionManager newManagerWithClock(
      CancelLocalRun cancelLocal, RequestEvict requestEvict, Clock clockToInject) {
    return new DurableEvictionManager(
        DURABLE_SLOTS, cancelLocal, requestEvict, DurableEvictionConfig.defaults(), clockToInject);
  }

  private static void registerWaiting(DurableEvictionManager manager, String key) {
    registerWaiting(manager, key, DEFAULT_POLICY);
  }

  private static void registerWaiting(
      DurableEvictionManager manager, String key, EvictionPolicy policy) {
    manager.registerRun(key, key, 1, policy);
    manager.markWaiting(key, "sleep", "resource-" + key);
  }

  @Nested
  @DisplayName("tick(): single eviction loop")
  class TickGroup {

    @Test
    @DisplayName(
        "spec: waiting exceeds TTL -> tick() sends SendEvictionRequest + cancelLocal + cache removal")
    void tick_ttlExpired_evictsRun() {
      List<String> evictedKeys = new ArrayList<>();
      List<String> cancelledKeys = new ArrayList<>();
      CancelLocalRun cancelLocal = key -> cancelledKeys.add(key);
      RequestEvict requestEvict = (key, record) -> evictedKeys.add(key);
      DurableEvictionManager manager = newManagerWithClock(cancelLocal, requestEvict, clock);

      registerWaiting(manager, "keyA");

      clock.advance(Duration.ofMinutes(5).plusSeconds(1));

      manager.tick();

      assertThat(evictedKeys).containsExactly("keyA");

      assertThat(cancelledKeys).containsExactly("keyA");

      assertThat(manager.cache().get("keyA")).isEmpty();
    }

    @Test
    @DisplayName("tick() with no candidate -> requestEvict/cancelLocal not called")
    void tick_noCandidate_doesNothing() {
      AtomicInteger evictCount = new AtomicInteger();
      AtomicInteger cancelCount = new AtomicInteger();
      CancelLocalRun cancelLocal = key -> cancelCount.incrementAndGet();
      RequestEvict requestEvict = (key, record) -> evictCount.incrementAndGet();
      DurableEvictionManager manager = newManagerWithClock(cancelLocal, requestEvict, clock);

      registerWaiting(manager, "keyA");

      manager.tick();

      assertThat(evictCount.get()).isZero();
      assertThat(cancelCount.get()).isZero();

      assertThat(manager.cache().get("keyA")).isPresent();
    }

    @Test
    @DisplayName("tick() with empty cache -> requestEvict/cancelLocal not called")
    void tick_emptyCache_doesNothing() {
      AtomicInteger evictCount = new AtomicInteger();
      AtomicInteger cancelCount = new AtomicInteger();
      CancelLocalRun cancelLocal = key -> cancelCount.incrementAndGet();
      RequestEvict requestEvict = (key, record) -> evictCount.incrementAndGet();
      DurableEvictionManager manager = newManagerWithClock(cancelLocal, requestEvict, clock);

      manager.tick();

      assertThat(evictCount.get()).isZero();
      assertThat(cancelCount.get()).isZero();
    }

    @Test
    @DisplayName(
        "tick() stops loop on failed candidate: successful prefix evicted, failed key kept + re-selection guard stops immediately (aligned with Go)")
    void tick_failedCandidateStopsLoop_successfulPrefixEvicted() {
      List<String> evictedKeys = new ArrayList<>();
      List<String> cancelledKeys = new ArrayList<>();
      CancelLocalRun cancelLocal = key -> cancelledKeys.add(key);

      RequestEvict requestEvict =
          (key, record) -> {
            evictedKeys.add(key);
            if ("keyB".equals(key)) {
              throw new HatchetRpcException(
                  "rpc failed for " + key, new RuntimeException("simulated status"));
            }
          };
      DurableEvictionManager manager = newManagerWithClock(cancelLocal, requestEvict, clock);

      registerWaiting(
          manager,
          "keyA",
          EvictionPolicy.builder().ttl(TTL).allowCapacityEviction(true).priority(0).build());
      registerWaiting(
          manager,
          "keyB",
          EvictionPolicy.builder().ttl(TTL).allowCapacityEviction(true).priority(10).build());

      clock.advance(Duration.ofMinutes(5).plusSeconds(1));

      manager.tick();

      assertThat(evictedKeys).containsExactly("keyA", "keyB");

      assertThat(cancelledKeys).containsExactly("keyA");

      assertThat(manager.cache().get("keyA")).isEmpty();

      assertThat(manager.cache().get("keyB")).isPresent();
    }

    @Test
    @DisplayName(
        "tick() with multiple candidates -> evict one by one until none left (evicted set prevents infinite loop)")
    void tick_multipleCandidates_evictsAllOnce() {
      Set<String> evictedKeys = new LinkedHashSet<>();
      Set<String> cancelledKeys = new LinkedHashSet<>();
      CancelLocalRun cancelLocal = key -> cancelledKeys.add(key);
      RequestEvict requestEvict = (key, record) -> evictedKeys.add(key);
      DurableEvictionManager manager = newManagerWithClock(cancelLocal, requestEvict, clock);

      registerWaiting(manager, "keyA");
      registerWaiting(manager, "keyB");
      registerWaiting(manager, "keyC");

      clock.advance(Duration.ofMinutes(5).plusSeconds(1));

      manager.tick();

      assertThat(evictedKeys).containsExactlyInAnyOrder("keyA", "keyB", "keyC");
      assertThat(cancelledKeys).containsExactlyInAnyOrder("keyA", "keyB", "keyC");

      assertThat(manager.cache().getAllWaiting()).isEmpty();
    }
  }

  @Nested
  @DisplayName("handleServerEviction: server-pushed eviction")
  class HandleServerEvictionGroup {

    @Test
    @DisplayName("spec: server push -> cancelLocal called + cache removal")
    void handleServerEviction_matchingInvocationCount_evictsRun() {
      List<String> cancelledKeys = new ArrayList<>();
      CancelLocalRun cancelLocal = key -> cancelledKeys.add(key);
      AtomicInteger evictCount = new AtomicInteger();
      RequestEvict requestEvict = (key, record) -> evictCount.incrementAndGet();
      DurableEvictionManager manager = newManager(cancelLocal, requestEvict);

      manager.registerRun("keyA", "dtaA", 2, DEFAULT_POLICY);

      manager.handleServerEviction("dtaA", 2);

      assertThat(cancelledKeys).containsExactly("keyA");

      assertThat(evictCount.get()).isZero();

      assertThat(manager.cache().get("keyA")).isEmpty();
    }

    @Test
    @DisplayName("invocationCount mismatch (stale) -> no-op")
    void handleServerEviction_staleInvocationCount_doesNothing() {
      AtomicInteger cancelCount = new AtomicInteger();
      CancelLocalRun cancelLocal = key -> cancelCount.incrementAndGet();
      RequestEvict requestEvict = (key, record) -> {};
      DurableEvictionManager manager = newManager(cancelLocal, requestEvict);

      manager.registerRun("keyA", "dtaA", 2, DEFAULT_POLICY);

      manager.handleServerEviction("dtaA", 1);

      assertThat(cancelCount.get()).isZero();

      assertThat(manager.cache().get("keyA")).isPresent();
    }

    @Test
    @DisplayName("unknown durableTaskExternalId -> no-op")
    void handleServerEviction_unknownDurableTaskExternalId_doesNothing() {
      AtomicInteger cancelCount = new AtomicInteger();
      CancelLocalRun cancelLocal = key -> cancelCount.incrementAndGet();
      RequestEvict requestEvict = (key, record) -> {};
      DurableEvictionManager manager = newManager(cancelLocal, requestEvict);

      manager.registerRun("keyA", "dtaA", 1, DEFAULT_POLICY);

      manager.handleServerEviction("unknown", 1);

      assertThat(cancelCount.get()).isZero();
      assertThat(manager.cache().get("keyA")).isPresent();
    }
  }

  @Nested
  @DisplayName("lifecycle: start/stop (idempotent, aligned with Go)")
  class LifecycleGroup {

    @Test
    @DisplayName("start() idempotent: multiple calls without exception")
    void start_isIdempotent() {
      CancelLocalRun cancelLocal = key -> {};
      RequestEvict requestEvict = (key, record) -> {};
      DurableEvictionManager manager = newManager(cancelLocal, requestEvict);

      try {
        assertThatCode(() -> manager.start()).doesNotThrowAnyException();
        assertThatCode(() -> manager.start()).doesNotThrowAnyException();
        assertThatCode(() -> manager.start()).doesNotThrowAnyException();
      } finally {
        manager.stop();
      }
    }

    @Test
    @DisplayName(
        "stop() idempotent: multiple calls without exception (including stop before start)")
    void stop_isIdempotent() {
      CancelLocalRun cancelLocal = key -> {};
      RequestEvict requestEvict = (key, record) -> {};
      DurableEvictionManager manager = newManager(cancelLocal, requestEvict);

      assertThatCode(() -> manager.stop()).doesNotThrowAnyException();

      manager.start();
      assertThatCode(() -> manager.stop()).doesNotThrowAnyException();
      assertThatCode(() -> manager.stop()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("after start + stop the manager is stopped (start again can restart)")
    void startThenStop_managerStopped() {
      CancelLocalRun cancelLocal = key -> {};
      RequestEvict requestEvict = (key, record) -> {};
      DurableEvictionManager manager = newManager(cancelLocal, requestEvict);

      manager.start();
      manager.stop();

      assertThatCode(
              () -> {
                manager.start();
                manager.stop();
              })
          .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("DurableEvictionConfig.defaults() = checkInterval=1s, reserveSlots=0, minWait=10s")
    void config_defaults_matchGoDefaults() {
      DurableEvictionConfig config = DurableEvictionConfig.defaults();

      assertThat(config.checkInterval()).isEqualTo(Duration.ofSeconds(1));
      assertThat(config.reserveSlots()).isZero();
      assertThat(config.minWaitForCapacityEviction()).isEqualTo(Duration.ofSeconds(10));
    }
  }

  @Nested
  @DisplayName("evictAllWaiting: evict all waiting on shutdown")
  class EvictAllWaitingGroup {

    @Test
    @DisplayName(
        "evictAllWaiting: multiple waiting -> best-effort send requests + evict all, returns evicted count")
    void evictAllWaiting_evictsAllWaitingReturnsCount() {
      List<String> evictedKeys = new ArrayList<>();
      List<String> cancelledKeys = new ArrayList<>();
      CancelLocalRun cancelLocal = key -> cancelledKeys.add(key);

      RequestEvict requestEvict = (key, record) -> evictedKeys.add(key);
      DurableEvictionManager manager = newManagerWithClock(cancelLocal, requestEvict, clock);

      registerWaiting(manager, "keyA");
      registerWaiting(manager, "keyB");
      registerWaiting(manager, "keyC");

      manager.registerRun("keyActive", "srActive", 1, DEFAULT_POLICY);

      int evicted = manager.evictAllWaiting();

      assertThat(evicted).isEqualTo(3);

      assertThat(evictedKeys).containsExactlyInAnyOrder("keyA", "keyB", "keyC");

      assertThat(cancelledKeys).containsExactlyInAnyOrder("keyA", "keyB", "keyC");

      assertThat(manager.cache().get("keyA")).isEmpty();
      assertThat(manager.cache().get("keyB")).isEmpty();
      assertThat(manager.cache().get("keyC")).isEmpty();

      assertThat(manager.cache().get("keyActive")).isPresent();
    }

    @Test
    @DisplayName(
        "evictAllWaiting: write WORKER_SHUTDOWN reason to each waiting record (aligned with Go rec.EvictionReason setting)")
    void evictAllWaiting_setsWorkerShutdownReasonOnEachRecord() {
      List<DurableRunRecord> seen = new ArrayList<>();
      CancelLocalRun cancelLocal = key -> {};
      RequestEvict requestEvict = (key, record) -> seen.add(record);
      DurableEvictionManager manager = newManagerWithClock(cancelLocal, requestEvict, clock);

      registerWaiting(manager, "keyA");

      manager.evictAllWaiting();

      assertThat(seen).hasSize(1);
      String reason = seen.get(0).evictionReason();
      assertThat(reason)
          .describedAs("shutdown path must write the reason to the record")
          .isNotEmpty();
      assertThat(reason)
          .describedAs(
              "reason must be the WORKER_SHUTDOWN text (aligned with Go buildEvictionReason)")
          .contains("Worker shutdown");

      assertThat(reason)
          .describedAs("reason should contain the waitKind description")
          .contains("sleep");
    }

    @Test
    @DisplayName(
        "evictAllWaiting stops the scheduling loop first (Go m.Stop()): verified indirectly by restart")
    void evictAllWaiting_stopsSchedulerFirst() {
      CancelLocalRun cancelLocal = key -> {};
      RequestEvict requestEvict = (key, record) -> {};
      DurableEvictionManager manager = newManagerWithClock(cancelLocal, requestEvict, clock);

      manager.start();
      try {

        manager.evictAllWaiting();

        assertThatCode(() -> manager.start()).doesNotThrowAnyException();
      } finally {
        manager.stop();
      }
    }

    @Test
    @DisplayName("evictAllWaiting with no waiting -> returns 0")
    void evictAllWaiting_noWaiting_returnsZero() {
      AtomicInteger cancelCount = new AtomicInteger();
      AtomicInteger evictCount = new AtomicInteger();
      CancelLocalRun cancelLocal = key -> cancelCount.incrementAndGet();
      RequestEvict requestEvict = (key, record) -> evictCount.incrementAndGet();
      DurableEvictionManager manager = newManagerWithClock(cancelLocal, requestEvict, clock);

      manager.registerRun("keyActive", "srActive", 1, DEFAULT_POLICY);

      int evicted = manager.evictAllWaiting();

      assertThat(evicted).isZero();
      assertThat(evictCount.get()).isZero();
      assertThat(cancelCount.get()).isZero();
      assertThat(manager.cache().get("keyActive")).isPresent();
    }
  }

  private static final class MutableFixedClock extends Clock {

    private Instant instant;
    private final ZoneOffset zone;

    MutableFixedClock(Instant fixed) {
      this.instant = fixed;
      this.zone = ZoneOffset.UTC;
    }

    void advance(Duration duration) {
      this.instant = this.instant.plus(duration);
    }

    @Override
    public ZoneOffset getZone() {
      return zone;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      throw new UnsupportedOperationException("MutableFixedClock does not support withZone");
    }

    @Override
    public Instant instant() {
      return instant;
    }
  }
}
