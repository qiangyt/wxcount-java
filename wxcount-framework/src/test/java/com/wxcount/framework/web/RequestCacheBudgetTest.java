/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.exception.SystemException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

class RequestCacheBudgetTest {

  @TempDir Path temporaryDirectory;

  @Test
  void rejectsReservationAboveBudgetBeforeCreatingCache() {
    RequestCacheBudget budget = new RequestCacheBudget(100, 1);
    RequestCacheBudget.Reservation reservation = budget.reserve(60);

    assertThatThrownBy(() -> budget.reserve(60)).isInstanceOf(SystemException.class);
    assertThat(budget.snapshot().reservedBytes()).isEqualTo(60);
    assertThat(budget.snapshot().activeRequests()).isEqualTo(1);

    budget.release(reservation);
    RequestCacheBudget.Reservation second = budget.reserve(60);
    budget.release(second);
    assertThat(budget.snapshot().reservedBytes()).isZero();
  }

  @Test
  void concurrentAcquisitionNeverExceedsBudgetAndReleasesEveryReservation() throws Exception {
    RequestCacheBudget budget = new RequestCacheBudget(100, 2);
    ExecutorService executor = Executors.newFixedThreadPool(8);
    List<Callable<Void>> tasks = new ArrayList<>();
    try {
      for (int index = 0; index < 8; index++) {
        tasks.add(
            () -> {
              try {
                RequestCacheBudget.Reservation reservation = budget.reserve(60);
                budget.release(reservation);
              } catch (SystemException expected) {
                assertThat(expected.getHttpStatus()).isEqualTo(503);
              }
              return null;
            });
      }
      List<Future<Void>> futures = executor.invokeAll(tasks);
      for (Future<Void> future : futures) {
        future.get();
      }
    } finally {
      executor.shutdownNow();
    }

    assertThat(budget.snapshot().reservedBytes()).isZero();
    assertThat(budget.snapshot().activeRequests()).isZero();
    assertThat(budget.snapshot().acquired() + budget.snapshot().rejected()).isEqualTo(8);
    assertThat(budget.snapshot().released()).isEqualTo(budget.snapshot().acquired());
  }

  @Test
  void failedDeleteRetainsReservationAndDirectoryUntilRetrySucceeds() throws Exception {
    RequestCacheBudget budget = new RequestCacheBudget(1024, 1);
    TemporaryRequestCache cache =
        TemporaryRequestCache.create(
            new org.springframework.mock.web.MockHttpServletRequest(), 10L, budget);
    Path directory = cache.directory();
    RuntimeException cleanupFailure = new IllegalStateException("delete failed");

    try (MockedStatic<Files> files = mockStatic(Files.class, CALLS_REAL_METHODS)) {
      files.when(() -> Files.walk(any(Path.class))).thenThrow(cleanupFailure);
      cache.delete();
    }

    assertThat(Files.isDirectory(directory)).isTrue();
    assertThat(budget.snapshot().reservedBytes()).isEqualTo(20L);
    assertThat(budget.snapshot().activeRequests()).isEqualTo(1);
    assertThat(budget.snapshot().cleanupFailures()).isEqualTo(1);

    cache.delete();

    assertThat(Files.exists(directory)).isFalse();
    assertThat(budget.snapshot().reservedBytes()).isZero();
    assertThat(budget.snapshot().activeRequests()).isZero();

    cache.delete();
    assertThat(budget.snapshot().released()).isEqualTo(1);
  }

  @Test
  void shutdownCleanupContinuesAfterRuntimeFailure() throws Exception {
    RequestCacheBudget budget = new RequestCacheBudget(1024, 2);
    Path first = Files.createDirectory(temporaryDirectory.resolve("first"));
    Path second = Files.createDirectory(temporaryDirectory.resolve("second"));
    RequestCacheBudget.Reservation firstReservation = budget.reserve(10);
    RequestCacheBudget.Reservation secondReservation = budget.reserve(10);
    budget.registerActiveCache(
        first, firstReservation, () -> TemporaryRequestCache.deleteTree(first));
    budget.registerActiveCache(
        second, secondReservation, () -> TemporaryRequestCache.deleteTree(second));

    try (MockedStatic<Files> files = mockStatic(Files.class, CALLS_REAL_METHODS)) {
      files.when(() -> Files.walk(first)).thenThrow(new IllegalStateException("delete failed"));
      TemporaryRequestCache.cleanupProcessOwnedDirectories(budget);
    }

    assertThat(Files.exists(first)).isTrue();
    assertThat(Files.exists(second)).isFalse();
    assertThat(budget.snapshot().cleanupFailures()).isEqualTo(1);
    assertThat(budget.snapshot().released()).isEqualTo(1);

    try (MockedStatic<Files> files = mockStatic(Files.class, CALLS_REAL_METHODS)) {
      files.when(() -> Files.walk(first)).thenThrow(new IllegalStateException("delete failed"));
      TemporaryRequestCache.cleanupProcessOwnedDirectories(budget);
    }
    assertThat(budget.snapshot().released()).isEqualTo(1);
  }

  @Test
  void cleanupFailureIsSuppressedAndDoesNotReplaceOriginalException() throws Exception {
    RequestCacheBudget budget = new RequestCacheBudget(1024, 1);
    TemporaryRequestCache cache =
        TemporaryRequestCache.create(
            new org.springframework.mock.web.MockHttpServletRequest(), 10L, budget);
    RequestBodyTooLargeException original =
        new RequestBodyTooLargeException("Request body exceeds the 1-byte limit");
    IOException cleanupFailure = new IOException("cleanup failed");

    try (MockedStatic<Files> files = mockStatic(Files.class, CALLS_REAL_METHODS)) {
      files.when(() -> Files.walk(cache.directory())).thenThrow(cleanupFailure);
      assertThat(cache.delete(original)).isFalse();
    }

    assertThat(original.getSuppressed()).containsExactly(cleanupFailure);
  }
}
