/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.EvictionPolicy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class DurableEvictionCacheTest {

  private static final Instant BASE_TIME = Instant.parse("2026-08-01T00:00:00Z");

  private static final Duration TTL = Duration.ofMinutes(5);

  private static final Duration MIN_WAIT_FOR_CAPACITY_EVICTION = Duration.ofSeconds(10);

  private static final EvictionPolicy DEFAULT_POLICY =
      EvictionPolicy.builder().ttl(TTL).allowCapacityEviction(true).priority(0).build();

  private Clock clock;

  @BeforeEach
  void setUp() {

    clock = Clock.fixed(BASE_TIME, ZoneOffset.UTC);
  }

  @Nested
  @DisplayName("reference counting: markWaiting/markActive maintain waitCount + waitingSince")
  class RefCountGroup {

    @Test
    @DisplayName("registerRun + markWaiting → waitCount=1, isWaiting=true, waitingSince=now")
    void markWaiting_once_setsWaitingState() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);
      cache.registerRun("keyA", "stepRunA", 1, clock.instant(), DEFAULT_POLICY);

      cache.markWaiting("keyA", clock.instant(), "sleep", "resource1");

      DurableRunRecord record = cache.get("keyA").orElseThrow();
      assertThat(record.waitCount()).isEqualTo(1);
      assertThat(record.isWaiting()).isTrue();
      assertThat(record.waitingSince()).isEqualTo(clock.instant());
      assertThat(record.waitKind()).isEqualTo("sleep");
      assertThat(record.waitResourceId()).isEqualTo("resource1");
    }

    @Test
    @DisplayName("nested markWaiting -> waitCount=2, waitingSince keeps the first value unchanged")
    void markWaiting_nested_incrementsCountKeepsSince() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);
      cache.registerRun("keyA", "stepRunA", 1, clock.instant(), DEFAULT_POLICY);
      Instant firstWait = clock.instant();
      cache.markWaiting("keyA", firstWait, "sleep", "resource1");

      Instant later = firstWait.plus(Duration.ofSeconds(30));
      cache.markWaiting("keyA", later, "sleep", "resource2");

      DurableRunRecord record = cache.get("keyA").orElseThrow();
      assertThat(record.waitCount()).isEqualTo(2);
      assertThat(record.isWaiting()).isTrue();
      assertThat(record.waitingSince()).isEqualTo(firstWait);
    }

    @Test
    @DisplayName(
        "markActive down to 0 -> isWaiting=false, waitingSince/waitKind/waitResourceId cleared")
    void markActive_toZero_clearsWaitingState() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);
      cache.registerRun("keyA", "stepRunA", 1, clock.instant(), DEFAULT_POLICY);
      cache.markWaiting("keyA", clock.instant(), "sleep", "resource1");
      cache.markWaiting("keyA", clock.instant(), "sleep", "resource2");

      cache.markActive("keyA", clock.instant());
      cache.markActive("keyA", clock.instant());

      DurableRunRecord record = cache.get("keyA").orElseThrow();
      assertThat(record.waitCount()).isZero();
      assertThat(record.isWaiting()).isFalse();
      assertThat(record.waitingSince()).isNull();
      assertThat(record.waitKind()).isNull();
      assertThat(record.waitResourceId()).isNull();
    }

    @Test
    @DisplayName("excessive markActive -> waitCount clamps to 0, never goes negative")
    void markActive_overZero_clampsToZero() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);
      cache.registerRun("keyA", "stepRunA", 1, clock.instant(), DEFAULT_POLICY);

      cache.markActive("keyA", clock.instant());

      DurableRunRecord record = cache.get("keyA").orElseThrow();
      assertThat(record.waitCount()).isZero();
      assertThat(record.isWaiting()).isFalse();
    }

    @Test
    @DisplayName(
        "markWaiting/markActive with unregistered key -> silently no-op (Go cache.go behavior)")
    void markWaitingOrActive_unknownKey_silentlyReturns() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);

      assertThatCode(() -> cache.markWaiting("unknown", clock.instant(), "sleep", "r"))
          .doesNotThrowAnyException();
      assertThatCode(() -> cache.markActive("unknown", clock.instant())).doesNotThrowAnyException();

      assertThat(cache.get("unknown")).isEmpty();
    }

    @Test
    @DisplayName("unregisterRun -> get/findKeyByDurableTaskExternalId both return empty")
    void unregisterRun_removesEntry() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);
      cache.registerRun("keyA", "durableTaskA", 1, clock.instant(), DEFAULT_POLICY);
      cache.markWaiting("keyA", clock.instant(), "sleep", "resource1");

      cache.unregisterRun("keyA");

      assertThat(cache.get("keyA")).isEmpty();
      assertThat(cache.findKeyByDurableTaskExternalId("durableTaskA")).isEmpty();
    }

    @Test
    @DisplayName("getAllWaiting returns only isWaiting() records, excluding active")
    void getAllWaiting_returnsOnlyWaitingEntries() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);
      cache.registerRun("keyActive", "stepRunActive", 1, clock.instant(), DEFAULT_POLICY);
      cache.registerRun("keyWaiting", "stepRunWaiting", 1, clock.instant(), DEFAULT_POLICY);
      cache.markWaiting("keyWaiting", clock.instant(), "sleep", "resource1");

      assertThat(cache.getAllWaiting())
          .extracting(DurableRunRecord::key)
          .containsExactlyInAnyOrder("keyWaiting");
    }
  }

  @Nested
  @DisplayName("candidate selection: selectEvictionCandidate (TTL -> capacity -> priority+age)")
  class CandidateSelectionGroup {

    @Test
    @DisplayName(
        "spec: active is never evicted; under capacity pressure pick waiting B over active A")
    void activeRun_neverEvicted_capacityPressurePicksWaiting() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);

      cache.registerRun("keyA", "stepRunA", 1, clock.instant(), DEFAULT_POLICY);

      cache.registerRun("keyB", "stepRunB", 1, clock.instant(), DEFAULT_POLICY);
      Instant waitStart = clock.instant();
      cache.markWaiting("keyB", waitStart, "sleep", "resource1");

      Instant now = waitStart.plus(Duration.ofSeconds(20));

      Optional<DurableRunRecord> candidate =
          cache.selectEvictionCandidate(
              now,  1,  0, MIN_WAIT_FOR_CAPACITY_EVICTION);

      assertThat(candidate).isPresent();
      assertThat(candidate.orElseThrow().key()).isEqualTo("keyB");

      assertThat(candidate.orElseThrow().evictionReason()).isNotEmpty();
    }

    @Test
    @DisplayName("spec: TTL expiry is evicted first, picked even without capacity pressure")
    void ttlExpired_pickedEvenWithoutCapacityPressure() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);
      cache.registerRun("keyB", "stepRunB", 1, clock.instant(), DEFAULT_POLICY);
      Instant waitStart = clock.instant();
      cache.markWaiting("keyB", waitStart, "sleep", "resource1");

      Instant now = waitStart.plus(TTL).plus(Duration.ofSeconds(1));

      Optional<DurableRunRecord> candidate =
          cache.selectEvictionCandidate(
              now,  10,  0, MIN_WAIT_FOR_CAPACITY_EVICTION);

      assertThat(candidate).isPresent();
      assertThat(candidate.orElseThrow().key()).isEqualTo("keyB");

      assertThat(candidate.orElseThrow().evictionReason()).isNotEmpty();
    }

    @Test
    @DisplayName("TTL not expired + no capacity pressure -> returns empty")
    void noTtlExpired_noCapacityPressure_returnsEmpty() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);
      cache.registerRun("keyB", "stepRunB", 1, clock.instant(), DEFAULT_POLICY);
      Instant waitStart = clock.instant();
      cache.markWaiting("keyB", waitStart, "sleep", "resource1");

      Instant now = waitStart.plus(Duration.ofSeconds(1));

      Optional<DurableRunRecord> candidate =
          cache.selectEvictionCandidate(
              now,  10,  0, MIN_WAIT_FOR_CAPACITY_EVICTION);

      assertThat(candidate).isEmpty();
    }

    @Test
    @DisplayName("capacity pressure: pick the waiting run with the lowest priority")
    void capacityPressure_picksLowestPriorityCandidate() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);

      EvictionPolicy policyLowPriority =
          EvictionPolicy.builder().ttl(TTL).allowCapacityEviction(true).priority(0).build();
      cache.registerRun("keyB", "stepRunB", 1, clock.instant(), policyLowPriority);

      EvictionPolicy policyHighPriority =
          EvictionPolicy.builder().ttl(TTL).allowCapacityEviction(true).priority(5).build();
      cache.registerRun("keyC", "stepRunC", 1, clock.instant(), policyHighPriority);

      Instant waitStart = clock.instant();
      cache.markWaiting("keyB", waitStart, "sleep", "r1");
      cache.markWaiting("keyC", waitStart, "sleep", "r2");

      Instant now = waitStart.plus(Duration.ofSeconds(20));

      Optional<DurableRunRecord> candidate =
          cache.selectEvictionCandidate(
              now,  2,  1, MIN_WAIT_FOR_CAPACITY_EVICTION);

      assertThat(candidate).isPresent();
      assertThat(candidate.orElseThrow().key()).isEqualTo("keyB");

      assertThat(candidate.orElseThrow().evictionReason()).isNotEmpty();
    }

    @Test
    @DisplayName(
        "non-evictable: capacity pressure does not pick allowCapacityEviction=false, but TTL expiry still can")
    void nonEvictable_excludedFromCapacityCandidatesButEligibleForTtl() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);

      EvictionPolicy nonEvictable =
          EvictionPolicy.builder().ttl(TTL).allowCapacityEviction(false).priority(0).build();
      cache.registerRun("keyNonEvictable", "stepRunNE", 1, clock.instant(), nonEvictable);
      Instant waitStart = clock.instant();
      cache.markWaiting("keyNonEvictable", waitStart, "sleep", "r1");

      Instant beforeTtl = waitStart.plus(Duration.ofSeconds(20));
      Optional<DurableRunRecord> capacityCandidate =
          cache.selectEvictionCandidate(
              beforeTtl,
               1,
               0,
              MIN_WAIT_FOR_CAPACITY_EVICTION);
      assertThat(capacityCandidate)
          .describedAs("non-evictable should not be a capacity candidate")
          .isEmpty();

      Instant afterTtl = waitStart.plus(TTL).plus(Duration.ofSeconds(1));
      Optional<DurableRunRecord> ttlCandidate =
          cache.selectEvictionCandidate(
              afterTtl,
               1,
               0,
              MIN_WAIT_FOR_CAPACITY_EVICTION);
      assertThat(ttlCandidate)
          .describedAs("TTL expiry takes precedence over allowCapacityEviction")
          .isPresent();
      assertThat(ttlCandidate.orElseThrow().key()).isEqualTo("keyNonEvictable");

      assertThat(ttlCandidate.orElseThrow().evictionReason()).isNotEmpty();
    }

    @Test
    @DisplayName("priority tie-break: same priority -> older waitingSince wins")
    void samePriority_olderWaitingSinceWins() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);
      cache.registerRun("keyB", "stepRunB", 1, clock.instant(), DEFAULT_POLICY);
      cache.registerRun("keyC", "stepRunC", 1, clock.instant(), DEFAULT_POLICY);

      Instant oldWait = clock.instant();
      cache.markWaiting("keyB", oldWait, "sleep", "r1");

      Instant newerWait = oldWait.plus(Duration.ofSeconds(5));
      cache.markWaiting("keyC", newerWait, "sleep", "r2");

      Instant now = oldWait.plus(Duration.ofSeconds(20));

      Optional<DurableRunRecord> candidate =
          cache.selectEvictionCandidate(
              now,  1,  0, MIN_WAIT_FOR_CAPACITY_EVICTION);

      assertThat(candidate).isPresent();
      assertThat(candidate.orElseThrow().key()).isEqualTo("keyB");
    }

    @Test
    @DisplayName("age tie-break: different priority -> lower priority wins, even with newer age")
    void differentPriority_lowerPriorityWinsOverOlderAge() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);
      EvictionPolicy policyLowPriority =
          EvictionPolicy.builder().ttl(TTL).allowCapacityEviction(true).priority(0).build();
      EvictionPolicy policyHighPriority =
          EvictionPolicy.builder().ttl(TTL).allowCapacityEviction(true).priority(5).build();
      cache.registerRun("keyB", "stepRunB", 1, clock.instant(), policyLowPriority);
      cache.registerRun("keyC", "stepRunC", 1, clock.instant(), policyHighPriority);

      Instant olderWait = clock.instant();
      cache.markWaiting("keyC", olderWait, "sleep", "rC");
      Instant newerWait = olderWait.plus(Duration.ofSeconds(5));
      cache.markWaiting("keyB", newerWait, "sleep", "rB");

      Instant now = olderWait.plus(Duration.ofSeconds(20));

      Optional<DurableRunRecord> candidate =
          cache.selectEvictionCandidate(
              now,  1,  0, MIN_WAIT_FOR_CAPACITY_EVICTION);

      assertThat(candidate).isPresent();

      assertThat(candidate.orElseThrow().key()).isEqualTo("keyB");
    }

    @Test
    @DisplayName("waitingCount < maxWaiting and no TTL expiry -> empty (no capacity pressure)")
    void waitingCountBelowMax_noTtlExpired_returnsEmpty() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);
      cache.registerRun("keyB", "stepRunB", 1, clock.instant(), DEFAULT_POLICY);
      Instant waitStart = clock.instant();
      cache.markWaiting("keyB", waitStart, "sleep", "r1");

      Instant now = waitStart.plus(Duration.ofSeconds(20));

      Optional<DurableRunRecord> candidate =
          cache.selectEvictionCandidate(
              now,  10,  0, MIN_WAIT_FOR_CAPACITY_EVICTION);

      assertThat(candidate).isEmpty();
    }

    @Test
    @DisplayName(
        "evictionReason: selected candidate carries a non-empty reason (with waitKind description, aligned with Go without binding internal constants)")
    void selectedCandidate_carriesNonEmptyEvictionReason() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);
      cache.registerRun("keyB", "stepRunB", 1, clock.instant(), DEFAULT_POLICY);
      Instant waitStart = clock.instant();
      cache.markWaiting("keyB", waitStart, "sleep", "resource1");

      Instant afterTtl = waitStart.plus(TTL).plus(Duration.ofSeconds(1));
      Optional<DurableRunRecord> ttlPicked =
          cache.selectEvictionCandidate(
              afterTtl,
               10,
               0,
              MIN_WAIT_FOR_CAPACITY_EVICTION);
      assertThat(ttlPicked).isPresent();
      String ttlReason = ttlPicked.orElseThrow().evictionReason();
      assertThat(ttlReason).describedAs("TTL branch evictionReason must be non-empty").isNotEmpty();
      assertThat(ttlReason)
          .describedAs("buildEvictionReason always contains the waitKind description")
          .contains("sleep");

      DurableEvictionCache cache2 = new DurableEvictionCache(clock);
      cache2.registerRun("capRun", "stepRunCap", 1, clock.instant(), DEFAULT_POLICY);
      Instant capWaitStart = clock.instant();
      cache2.markWaiting("capRun", capWaitStart, "sleep", "resource2");
      Instant capNow = capWaitStart.plus(Duration.ofSeconds(20));
      Optional<DurableRunRecord> capPicked =
          cache2.selectEvictionCandidate(
              capNow,  1,  0, MIN_WAIT_FOR_CAPACITY_EVICTION);
      assertThat(capPicked).isPresent();
      String capReason = capPicked.orElseThrow().evictionReason();
      assertThat(capReason)
          .describedAs("capacity branch evictionReason must be non-empty")
          .isNotEmpty();
      assertThat(capReason)
          .describedAs("buildEvictionReason always contains the waitKind description")
          .contains("sleep");
    }
  }
}
