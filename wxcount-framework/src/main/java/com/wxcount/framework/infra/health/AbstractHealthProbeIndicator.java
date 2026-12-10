/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.health;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;

@Slf4j
public abstract class AbstractHealthProbeIndicator implements HealthIndicator {

  public static final String OK = "OK";

  @SuppressWarnings("PMD.DoNotUseThreads")
  private static final ExecutorService HEALTH_EXECUTOR =
      Executors.newVirtualThreadPerTaskExecutor();

  private final Duration timeout;

  @SuppressWarnings("PMD.UseConcurrentHashMap")
  private final Map<String, Callable<Void>> probes = new LinkedHashMap<>();

  protected AbstractHealthProbeIndicator(Duration timeout) {
    this.timeout = timeout;
  }

  protected final void registerProbe(String name, Callable<Void> probe) {
    probes.put(name, probe);
  }

  @SuppressWarnings("PMD.EmptyMethodInAbstractClassShouldBeAbstract")
  protected Health preCheck() {
    return null;
  }

  @SuppressWarnings({"PMD.DoNotUseThreads", "PMD.EmptyCatchBlock"})
  protected Health probe() {
    Health earlyExit = preCheck();
    if (earlyExit != null) {
      return earlyExit;
    }

    @SuppressWarnings("PMD.UseConcurrentHashMap")
    Map<String, CompletableFuture<ProbeOutcome>> futures = new LinkedHashMap<>();
    for (Map.Entry<String, Callable<Void>> entry : probes.entrySet()) {
      Callable<Void> probe = entry.getValue();
      CompletableFuture<ProbeOutcome> future =
          CompletableFuture.supplyAsync(
              () -> {
                try {
                  probe.call();
                  return ProbeOutcome.ok();
                } catch (Exception e) {

                  if (log.isDebugEnabled()) {
                    log.debug(
                        "[health-probe] probe {} failed: {}", entry.getKey(), e.getMessage(), e);
                  }
                  return ProbeOutcome.failed(describe(e));
                }
              },
              HEALTH_EXECUTOR);
      futures.put(entry.getKey(), future);
    }

    CompletableFuture<Void> all =
        CompletableFuture.allOf(futures.values().toArray(new CompletableFuture<?>[0]));
    try {
      all.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
    } catch (TimeoutException e) {

      if (log.isDebugEnabled()) {
        log.debug("[health-probe] probe window timeout after {}", timeout);
      }
    } catch (ExecutionException e) {

      throw new SystemException(SystemErrorCode.INTERNAL_ERROR, e);
    } catch (InterruptedException e) {
      if (log.isDebugEnabled()) {
        log.debug("[health-probe] probe wait interrupted");
      }
      Thread.currentThread().interrupt();
    }

    @SuppressWarnings("PMD.UseConcurrentHashMap")
    Map<String, Object> details = new LinkedHashMap<>();
    boolean allUp = true;
    for (Map.Entry<String, CompletableFuture<ProbeOutcome>> entry : futures.entrySet()) {
      String name = entry.getKey();
      CompletableFuture<ProbeOutcome> future = entry.getValue();
      if (!future.isDone()) {
        future.cancel(true);
        details.put(name, "timeout after " + timeout);
        allUp = false;
        continue;
      }
      ProbeOutcome outcome = future.join();
      if (outcome.success) {
        details.put(name, OK);
      } else {
        details.put(name, outcome.error);
        allUp = false;
      }
    }
    return (allUp ? Health.up() : Health.down()).withDetails(details).build();
  }

  private static final class ProbeOutcome {
    private final boolean success;
    private final String error;

    private ProbeOutcome(boolean success, String error) {
      this.success = success;
      this.error = error;
    }

    static ProbeOutcome ok() {
      return new ProbeOutcome(true, null);
    }

    static ProbeOutcome failed(String error) {
      return new ProbeOutcome(false, error);
    }
  }

  @Override
  public Health health() {
    return probe();
  }

  protected Health withErrorKey(Health raw, String probeName) {
    if (Status.UP.equals(raw.getStatus())) {
      return raw;
    }
    Object error = raw.getDetails().get(probeName);
    return Health.down().withDetail("error", error).build();
  }

  private static String describe(Throwable t) {
    return t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
  }
}
