/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;

@Slf4j
final class TemporaryRequestCache {

  private static final RequestCacheBudget GLOBAL_BUDGET = createGlobalBudget();

  private final Path directory;
  private final Path bodyFile;
  private final long bodySize;
  private final RequestCacheBudget budget;
  private final RequestCacheBudget.Reservation reservation;

  private TemporaryRequestCache(
      Path directory,
      Path bodyFile,
      long bodySize,
      RequestCacheBudget budget,
      RequestCacheBudget.Reservation reservation) {
    this.directory = directory;
    this.bodyFile = bodyFile;
    this.bodySize = bodySize;
    this.budget = budget;
    this.reservation = reservation;
  }

  private static RequestCacheBudget createGlobalBudget() {
    RequestCacheBudget budget = new RequestCacheBudget();
    Runtime.getRuntime()
        .addShutdownHook(
            new Thread(
                () -> cleanupProcessOwnedDirectories(budget), "wxcount-request-cache-cleanup"));
    return budget;
  }

  static RequestCacheBudget globalBudget() {
    return GLOBAL_BUDGET;
  }

  static TemporaryRequestCache create(
      HttpServletRequest request, long maxBytes, RequestCacheBudget budget) throws IOException {
    RequestCacheBudget.Reservation reservation = budget.reserveRequest(maxBytes);
    Path directory = null;
    try {
      directory = Files.createTempDirectory("wxcount-request-");
      Path cacheDirectory = directory;
      budget.registerActiveCache(directory, reservation, () -> deleteTree(cacheDirectory));
      Path bodyFile = directory.resolve("body.tmp");
      long bodySize = readBounded(request, bodyFile, maxBytes);
      return new TemporaryRequestCache(directory, bodyFile, bodySize, budget, reservation);
    } catch (IOException | RuntimeException ex) {
      boolean cleaned = directory == null;
      if (cleaned) {
        budget.release(reservation);
      } else {
        try {
          cleaned = budget.cleanup(directory, reservation);
        } catch (IOException | RuntimeException cleanupFailure) {
          ex.addSuppressed(cleanupFailure);
        }
      }
      if (!cleaned && log.isDebugEnabled()) {

        log.debug("Retaining failed request cache cleanup for retry, directory={}", directory);
      }
      throw ex;
    }
  }

  private static long readBounded(HttpServletRequest request, Path target, long maxBytes)
      throws IOException {
    try (InputStream source = request.getInputStream();
        OutputStream cache = Files.newOutputStream(target)) {
      byte[] buffer = new byte[8192];
      long total = 0;
      while (true) {
        long remaining = maxBytes - total;
        int permitted = (int) Math.min(buffer.length, remaining == 0 ? 1 : remaining);
        int count = source.read(buffer, 0, permitted);
        if (count == -1) {
          return total;
        }
        cache.write(buffer, 0, count);
        total += count;
        if (total > maxBytes) {
          throw new RequestBodyTooLargeException(
              "Request body exceeds the " + maxBytes + "-byte limit");
        }
      }
    }
  }

  Path directory() {
    return directory;
  }

  Path bodyFile() {
    return bodyFile;
  }

  long bodySize() {
    return bodySize;
  }

  boolean delete() {
    return delete(null);
  }

  boolean delete(Throwable original) {
    try {
      return budget.cleanup(directory, reservation);
    } catch (IOException | RuntimeException ex) {
      if (original != null) {
        original.addSuppressed(ex);
      }
      return false;
    }
  }

  static void cleanupProcessOwnedDirectories(RequestCacheBudget budget) {
    budget.cleanupAllRegistered();
  }

  static void deleteTree(Path directory) throws IOException {
    if (!Files.exists(directory)) {
      return;
    }
    try (Stream<Path> paths = Files.walk(directory)) {
      for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.deleteIfExists(path);
      }
    }
  }
}
