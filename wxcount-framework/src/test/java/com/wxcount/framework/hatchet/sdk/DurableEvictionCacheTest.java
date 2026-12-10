package com.wxcount.framework.hatchet.sdk;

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
  @DisplayName("引用计数：markWaiting/markActive 维护 waitCount + waitingSince")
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
    @DisplayName("嵌套 markWaiting → waitCount=2, waitingSince 保留首次值不变")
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
    @DisplayName("markActive 减到 0 → isWaiting=false, waitingSince/waitKind/waitResourceId 清空")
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
    @DisplayName("markActive 过度调用 → waitCount clamp 0 不变负")
    void markActive_overZero_clampsToZero() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);
      cache.registerRun("keyA", "stepRunA", 1, clock.instant(), DEFAULT_POLICY);

      cache.markActive("keyA", clock.instant());

      DurableRunRecord record = cache.get("keyA").orElseThrow();
      assertThat(record.waitCount()).isZero();
      assertThat(record.isWaiting()).isFalse();
    }

    @Test
    @DisplayName("markWaiting/markActive 未注册 key → silently no-op（Go cache.go 行为）")
    void markWaitingOrActive_unknownKey_silentlyReturns() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);

      assertThatCode(() -> cache.markWaiting("unknown", clock.instant(), "sleep", "r"))
          .doesNotThrowAnyException();
      assertThatCode(() -> cache.markActive("unknown", clock.instant())).doesNotThrowAnyException();

      assertThat(cache.get("unknown")).isEmpty();
    }

    @Test
    @DisplayName("unregisterRun → get/findKeyByDurableTaskExternalId 均返回空")
    void unregisterRun_removesEntry() {
      DurableEvictionCache cache = new DurableEvictionCache(clock);
      cache.registerRun("keyA", "durableTaskA", 1, clock.instant(), DEFAULT_POLICY);
      cache.markWaiting("keyA", clock.instant(), "sleep", "resource1");

      cache.unregisterRun("keyA");

      assertThat(cache.get("keyA")).isEmpty();
      assertThat(cache.findKeyByDurableTaskExternalId("durableTaskA")).isEmpty();
    }

    @Test
    @DisplayName("getAllWaiting 仅返回 isWaiting() 记录，排除 active")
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
  @DisplayName("候选选择：selectEvictionCandidate（TTL→容量→priority+age）")
  class CandidateSelectionGroup {

    @Test
    @DisplayName("spec: active 不被驱逐，容量压力下选 waiting 的 B 不选 active 的 A")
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
    @DisplayName("spec: TTL 到期优先驱逐，即便无容量压力也选出")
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
    @DisplayName("TTL 未到期 + 无容量压力 → 返回 empty")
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
    @DisplayName("容量压力：选 priority 最低的 waiting run")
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
    @DisplayName("non-evictable：容量压力不选 allowCapacityEviction=false，但 TTL 到期仍可选")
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
      assertThat(capacityCandidate).describedAs("non-evictable 不应作为容量候选").isEmpty();

      Instant afterTtl = waitStart.plus(TTL).plus(Duration.ofSeconds(1));
      Optional<DurableRunRecord> ttlCandidate =
          cache.selectEvictionCandidate(
              afterTtl,
               1,
               0,
              MIN_WAIT_FOR_CAPACITY_EVICTION);
      assertThat(ttlCandidate).describedAs("TTL 到期优先于 allowCapacityEviction").isPresent();
      assertThat(ttlCandidate.orElseThrow().key()).isEqualTo("keyNonEvictable");

      assertThat(ttlCandidate.orElseThrow().evictionReason()).isNotEmpty();
    }

    @Test
    @DisplayName("priority tie-break：同 priority → waitingSince 老的优先")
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
    @DisplayName("age tie-break：不同 priority → priority 低的优先，即使 age 更新")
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
    @DisplayName("waitingCount < maxWaiting 且无 TTL 到期 → empty（无容量压力）")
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
    @DisplayName("evictionReason：选中 candidate 携带非空 reason（含 waitKind 描述，对齐 Go 不绑定内部常量）")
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
      assertThat(ttlReason).describedAs("TTL 分支 evictionReason 必须非空").isNotEmpty();
      assertThat(ttlReason).describedAs("buildEvictionReason 总含 waitKind 描述").contains("sleep");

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
      assertThat(capReason).describedAs("容量分支 evictionReason 必须非空").isNotEmpty();
      assertThat(capReason).describedAs("buildEvictionReason 总含 waitKind 描述").contains("sleep");
    }
  }
}
