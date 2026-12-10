package com.wxcount.framework.hatchet.sdk;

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
  @DisplayName("tick()：单轮驱逐循环")
  class TickGroup {

    @Test
    @DisplayName("spec: waiting 超 TTL → tick() 发 SendEvictionRequest + cancelLocal + cache 移除")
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
    @DisplayName("tick() 无候选 → requestEvict/cancelLocal 不调用")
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
    @DisplayName("tick() cache 为空 → requestEvict/cancelLocal 不调用")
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
    @DisplayName("tick() 失败候选停止循环：成功前缀驱逐，失败 key 保留 + 重选 guard 命中即停（对齐 Go）")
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
    @DisplayName("tick() 多候选 → 逐个驱逐直到无候选（evicted 防死循环）")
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
  @DisplayName("handleServerEviction：服务端推送驱逐")
  class HandleServerEvictionGroup {

    @Test
    @DisplayName("spec: 服务端推送 → cancelLocal 调用 + cache 移除")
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
    @DisplayName("invocationCount 不匹配（stale）→ no-op")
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
    @DisplayName("未知 durableTaskExternalId → no-op")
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
  @DisplayName("生命周期：start/stop（幂等，对齐 Go）")
  class LifecycleGroup {

    @Test
    @DisplayName("start() 幂等：多次调用无异常")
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
    @DisplayName("stop() 幂等：多次调用无异常（含未 start 即 stop）")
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
    @DisplayName("start + stop 后 manager 已停止（再 start 可重启）")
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
  @DisplayName("evictAllWaiting：关闭时驱逐所有 waiting")
  class EvictAllWaitingGroup {

    @Test
    @DisplayName("evictAllWaiting：多个 waiting → best-effort 发请求 + 驱逐全部，返回驱逐数")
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
        "evictAllWaiting：给每个 waiting record 写 WORKER_SHUTDOWN 原因（对齐 Go rec.EvictionReason 设置）")
    void evictAllWaiting_setsWorkerShutdownReasonOnEachRecord() {
      List<DurableRunRecord> seen = new ArrayList<>();
      CancelLocalRun cancelLocal = key -> {};
      RequestEvict requestEvict = (key, record) -> seen.add(record);
      DurableEvictionManager manager = newManagerWithClock(cancelLocal, requestEvict, clock);

      registerWaiting(manager, "keyA");

      manager.evictAllWaiting();

      assertThat(seen).hasSize(1);
      String reason = seen.get(0).evictionReason();
      assertThat(reason).describedAs("shutdown 路径必须给 record 写入原因").isNotEmpty();
      assertThat(reason)
          .describedAs("原因必须是 WORKER_SHUTDOWN 文案（对齐 Go buildEvictionReason）")
          .contains("Worker shutdown");

      assertThat(reason).describedAs("原因应含 waitKind 描述").contains("sleep");
    }

    @Test
    @DisplayName("evictAllWaiting 先停调度循环（Go m.Stop()）：可重新 start 间接验证")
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
    @DisplayName("evictAllWaiting 无 waiting → 返回 0")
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
      throw new UnsupportedOperationException("MutableFixedClock 不支持 withZone");
    }

    @Override
    public Instant instant() {
      return instant;
    }
  }
}
