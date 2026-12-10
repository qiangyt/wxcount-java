/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.health;

import java.time.Duration;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AbstractHealthProbeIndicator multi-probe base class")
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
  @DisplayName("all probes succeed -> UP, details contain each probe name -> OK")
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
  @DisplayName(
      "any probe throws -> DOWN, the failing sub-item contains message, other sub-items still OK")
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
  @DisplayName("probe timeout -> DOWN, the corresponding sub-item contains timeout")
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
  @DisplayName("preCheck returns non-null -> short-circuits directly, no probe executed")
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
  @DisplayName("multi-probe registration order = order of appearance in details")
  void registrationOrderPreservedInDetails() {
    StubIndicator indicator = new StubIndicator(Duration.ofSeconds(1));
    indicator.add("first", () -> null);
    indicator.add("second", () -> null);
    indicator.add("third", () -> null);

    Health health = indicator.health();

    assertThat(health.getDetails().keySet()).containsExactly("first", "second", "third");
  }

  @Test
  @DisplayName("health check implements HealthIndicator interface")
  void implementsHealthIndicator() {
    StubIndicator indicator = new StubIndicator(Duration.ofSeconds(1));

    assertThat(indicator).isInstanceOf(HealthIndicator.class);
  }

  @Test
  @DisplayName("probe message null -> sub-item falls back to exception class name")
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
  @DisplayName("withErrorKey moves the DOWN probe-name key to error, UP returned as-is")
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
  @DisplayName("withErrorKey returns UP status as-is (no error key)")
  void withErrorKey_upReturnedAsIs() {
    StubIndicator indicator = new StubIndicator(Duration.ofSeconds(1));
    Health up = Health.up().withDetail("probe", AbstractHealthProbeIndicator.OK).build();

    Health remapped = indicator.withErrorKey(up, "probe");

    assertThat(remapped.getStatus()).isEqualTo(Status.UP);
    assertThat(remapped.getDetails()).doesNotContainKey("error");
  }

  @Test
  @DisplayName("zero probes -> UP and details empty")
  void noProbes_returnsUpWithEmptyDetails() {
    StubIndicator indicator = new StubIndicator(Duration.ofSeconds(1));

    Health health = indicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.UP);
    assertThat(health.getDetails()).isEmpty();
  }

  @Test
  @DisplayName("base class provides OK constant")
  void okConstantExists() {
    assertThat(AbstractHealthProbeIndicator.OK).isEqualTo("OK");
  }

  @Test
  @DisplayName(
      "calling thread interrupted while waiting -> interrupt flag restored, probes cancel-marked")
  void callingThreadInterrupted_restoresInterruptFlag() {

    StubIndicator indicator = new StubIndicator(Duration.ofSeconds(5));
    indicator.add(
        "slow",
        () -> {
          Thread.sleep(5000);
          return null;
        });

    Thread target = Thread.currentThread();
    Thread interrupter =
        new Thread(
            () -> {
              try {
                Thread.sleep(100);
              } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
              }
              target.interrupt();
            });

    try {
      interrupter.start();
      Health health = indicator.health();

      assertThat(health.getStatus()).isEqualTo(Status.DOWN);

      assertThat(Thread.currentThread().isInterrupted())
          .as("calling thread interrupt flag should be restored")
          .isTrue();
    } finally {
      interrupter.interrupt();
      Thread.interrupted();
    }
  }

  @Test
  @DisplayName(
      "multi-probe concurrent wait: total time ~ slowest single probe (max) not serial accumulation (sum)")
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
  @DisplayName(
      "multi-probe concurrent wait timeout: unified teardown at window end, unfinished probes marked timeout, total time ~ timeout not N*timeout")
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
