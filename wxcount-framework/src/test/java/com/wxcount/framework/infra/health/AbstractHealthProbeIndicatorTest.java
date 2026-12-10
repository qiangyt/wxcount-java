package com.wxcount.framework.infra.health;

import java.time.Duration;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AbstractHealthProbeIndicator 多探活基类")
class AbstractHealthProbeIndicatorTest {

  static class StubIndicator extends AbstractHealthProbeIndicator {

    private Health earlyExit;

    StubIndicator(Duration timeout) {
      super(timeout);
    }

    void add(String name, Callable<Void> probe) {
      registerProbe(name, probe);
    }

    void setEarlyExit(Health earlyExit) {
      this.earlyExit = earlyExit;
    }

    @Override
    protected Health preCheck() {
      return earlyExit;
    }
  }

  @Test
  @DisplayName("全部探活成功返回 UP，details 含每个探活名→OK")
  void allProbesSucceed_returnsUp() {
    StubIndicator indicator = new StubIndicator(Duration.ofSeconds(1));
    indicator.add("a", () -> null);
    indicator.add("b", () -> null);

    Health health = indicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.UP);
    assertThat(health.getDetails())
        .containsEntry("a", AbstractHealthProbeIndicator.OK)
        .containsEntry("b", AbstractHealthProbeIndicator.OK);
  }

  @Test
  @DisplayName("任一探活抛异常返回 DOWN，异常子项含 message，其他子项仍 OK")
  void oneProbeThrows_returnsDownWithErrorDetail() {
    StubIndicator indicator = new StubIndicator(Duration.ofSeconds(1));
    indicator.add("a", () -> null);
    indicator.add(
        "b",
        () -> {
          throw new RuntimeException("boom");
        });

    Health health = indicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails().get("a")).isEqualTo(AbstractHealthProbeIndicator.OK);
    assertThat(health.getDetails().get("b").toString()).contains("boom");
  }

  @Test
  @DisplayName("探活超时返回 DOWN，对应子项含 timeout")
  void probeTimeout_returnsDownWithTimeoutDetail() {
    StubIndicator indicator = new StubIndicator(Duration.ofMillis(50));
    indicator.add(
        "slow",
        () -> {
          Thread.sleep(2000);
          return null;
        });

    Health health = indicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails().get("slow").toString()).contains("timeout");
  }

  @Test
  @DisplayName("preCheck 返回非 null 时直接短路，不执行任何探活")
  void preCheckShortCircuits_returnsEarlyExit() {
    StubIndicator indicator = new StubIndicator(Duration.ofSeconds(1));
    indicator.add(
        "a",
        () -> {
          throw new AssertionError("probe should not run when preCheck short-circuits");
        });
    Health early = Health.down().withDetail("error", "client unavailable").build();
    indicator.setEarlyExit(early);

    Health health = indicator.health();

    assertThat(health).isSameAs(early);
  }

  @Test
  @DisplayName("多探活注册顺序 = details 中出现顺序")
  void registrationOrderPreservedInDetails() {
    StubIndicator indicator = new StubIndicator(Duration.ofSeconds(1));
    indicator.add("first", () -> null);
    indicator.add("second", () -> null);
    indicator.add("third", () -> null);

    Health health = indicator.health();

    assertThat(health.getDetails().keySet()).containsExactly("first", "second", "third");
  }

  @Test
  @DisplayName("健康检查实现 HealthIndicator 接口")
  void implementsHealthIndicator() {
    StubIndicator indicator = new StubIndicator(Duration.ofSeconds(1));

    assertThat(indicator).isInstanceOf(HealthIndicator.class);
  }

  @Test
  @DisplayName("探活 message 为 null 时子项回落到异常类名")
  void nullMessage_fallsBackToClassName() {
    StubIndicator indicator = new StubIndicator(Duration.ofSeconds(1));
    indicator.add(
        "a",
        () -> {
          throw new IllegalStateException();
        });

    Health health = indicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails().get("a").toString()).contains("IllegalStateException");
  }

  @Test
  @DisplayName("withErrorKey 把 DOWN 的探活名 key 搬到 error，UP 原样返回")
  void withErrorKey_remapsDownDetail() {
    StubIndicator indicator = new StubIndicator(Duration.ofSeconds(1));
    indicator.add(
        "probe",
        () -> {
          throw new RuntimeException("fail");
        });
    Health raw = indicator.health();

    Health remapped = indicator.withErrorKey(raw, "probe");

    assertThat(remapped.getStatus()).isEqualTo(Status.DOWN);
    assertThat(remapped.getDetails()).containsKey("error").doesNotContainKey("probe");
    assertThat(remapped.getDetails().get("error").toString()).contains("fail");
  }

  @Test
  @DisplayName("withErrorKey 对 UP 状态原样返回（无 error key）")
  void withErrorKey_upReturnedAsIs() {
    StubIndicator indicator = new StubIndicator(Duration.ofSeconds(1));
    Health up = Health.up().withDetail("probe", AbstractHealthProbeIndicator.OK).build();

    Health remapped = indicator.withErrorKey(up, "probe");

    assertThat(remapped.getStatus()).isEqualTo(Status.UP);
    assertThat(remapped.getDetails()).doesNotContainKey("error");
  }

  @Test
  @DisplayName("零探活时返回 UP 且 details 为空")
  void noProbes_returnsUpWithEmptyDetails() {
    StubIndicator indicator = new StubIndicator(Duration.ofSeconds(1));

    Health health = indicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.UP);
    assertThat(health.getDetails()).isEmpty();
  }

  @Test
  @DisplayName("基类提供 OK 常量")
  void okConstantExists() {
    assertThat(AbstractHealthProbeIndicator.OK).isEqualTo("OK");
  }

  @Test
  @DisplayName("多探活并发等待：总耗时 ≈ 最慢单探活（max）而非串行累加（sum）")
  void parallelProbes_totalTimeIsMaxNotSum() {

    StubIndicator indicator = new StubIndicator(Duration.ofMillis(600));
    indicator.add(
        "a",
        () -> {
          Thread.sleep(400);
          return null;
        });
    indicator.add(
        "b",
        () -> {
          Thread.sleep(400);
          return null;
        });

    long start = System.nanoTime();
    Health health = indicator.health();
    long elapsedMs = (System.nanoTime() - start) / 1_000_000;

    assertThat(health.getStatus()).isEqualTo(Status.UP);
    assertThat(elapsedMs).isLessThan(700L);
  }

  @Test
  @DisplayName("多探活并发等待超时：窗口结束统一收尾，未完成探活标 timeout，总耗时 ≈ timeout 而非 N×timeout")
  void parallelProbesTimeout_totalTimeIsTimeoutNotNTimes() {

    StubIndicator indicator = new StubIndicator(Duration.ofMillis(300));
    indicator.add(
        "slow-a",
        () -> {
          Thread.sleep(2000);
          return null;
        });
    indicator.add(
        "slow-b",
        () -> {
          Thread.sleep(2000);
          return null;
        });

    long start = System.nanoTime();
    Health health = indicator.health();
    long elapsedMs = (System.nanoTime() - start) / 1_000_000;

    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails().get("slow-a").toString()).contains("timeout");
    assertThat(health.getDetails().get("slow-b").toString()).contains("timeout");
    assertThat(elapsedMs).isLessThan(500L);
  }
}
