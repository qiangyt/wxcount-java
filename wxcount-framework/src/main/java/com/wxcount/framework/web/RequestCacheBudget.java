/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BusinessException;
import com.wxcount.common.exception.SystemException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class RequestCacheBudget {

  public static final long DEFAULT_MAX_BYTES = 4L * 1024 * 1024 * 1024;

  public static final int DEFAULT_MAX_REQUESTS = 64;

  private final long maxBytes;
  private final int maxRequests;
  private final ReentrantLock lock = new ReentrantLock();
  private final AtomicLong reservedBytes = new AtomicLong();
  private final AtomicLong activeRequests = new AtomicLong();
  private final AtomicLong acquired = new AtomicLong();
  private final AtomicLong released = new AtomicLong();
  private final AtomicLong rejected = new AtomicLong();
  private final AtomicLong cleanupFailures = new AtomicLong();
  private final Map<Path, CacheEntry> activeCaches = new ConcurrentHashMap<>();
  private final Map<Path, CacheEntry> pendingCleanups = new ConcurrentHashMap<>();

  public RequestCacheBudget() {
    this(
        Long.getLong("wxcount.request-cache.max-bytes", DEFAULT_MAX_BYTES),
        Integer.getInteger("wxcount.request-cache.max-requests", DEFAULT_MAX_REQUESTS));
  }

  public RequestCacheBudget(long maxBytes, int maxRequests) {
    if (maxBytes < 0 || maxRequests < 1) {
      throw new BusinessException(
          SystemErrorCode.INVALID_ARGUMENT,
          "Request cache budget must be non-negative with at least one request");
    }
    this.maxBytes = maxBytes;
    this.maxRequests = maxRequests;
  }

  public Reservation reserveRequest(long maxBodyBytes) {
    if (maxBodyBytes < 0 || maxBodyBytes > Long.MAX_VALUE / 2L) {
      throw new BusinessException(
          SystemErrorCode.INVALID_ARGUMENT,
          "maxBodyBytes exceeds the supported cache budget range");
    }
    retryFailedCleanups();
    long worstCaseBytes = Math.multiplyExact(maxBodyBytes, 2L);
    return reserve(worstCaseBytes);
  }

  public Reservation reserve(long bytes) {
    lock.lock();
    try {
      if (bytes < 0
          || bytes > maxBytes - reservedBytes.get()
          || activeRequests.get() >= maxRequests) {
        rejected.incrementAndGet();
        log.warn(
            "Request cache budget rejected: requestedBytes={}, reservedBytes={}, maxBytes={}, activeRequests={}, maxRequests={}",
            bytes,
            reservedBytes.get(),
            maxBytes,
            activeRequests.get(),
            maxRequests);
        throw new RequestCacheBudgetExceededException();
      }
      reservedBytes.addAndGet(bytes);
      activeRequests.incrementAndGet();
      acquired.incrementAndGet();
      if (log.isDebugEnabled()) {
        log.debug(
            "Request cache reserved: bytes={}, reservedBytes={}, activeRequests={}",
            bytes,
            reservedBytes.get(),
            activeRequests.get());
      }
      return new Reservation(bytes);
    } finally {
      lock.unlock();
    }
  }

  public void release(Reservation reservation) {
    if (reservation == null || !reservation.markReleased()) {
      return;
    }
    lock.lock();
    try {
      reservedBytes.addAndGet(-reservation.bytes());
      activeRequests.decrementAndGet();
      released.incrementAndGet();
    } finally {
      lock.unlock();
    }
    if (log.isDebugEnabled()) {
      log.debug(
          "Request cache released: bytes={}, reservedBytes={}, activeRequests={}",
          reservation.bytes(),
          reservedBytes.get(),
          activeRequests.get());
    }
  }

  void registerActiveCache(Path directory, Reservation reservation, CleanupAction cleanupAction) {
    activeCaches.put(directory, new CacheEntry(directory, reservation, cleanupAction));
  }

  boolean cleanup(Path directory, Reservation reservation) throws IOException {
    CacheEntry entry = activeCaches.get(directory);
    if (entry == null) {
      entry = pendingCleanups.get(directory);
    }
    return entry == null || entry.cleanup(this, reservation);
  }

  void retryFailedCleanups() {
    for (CacheEntry entry : List.copyOf(pendingCleanups.values())) {
      retryCleanup(entry);
    }
  }

  void cleanupAllRegistered() {
    List<CacheEntry> entries = new ArrayList<>(activeCaches.values());
    entries.addAll(pendingCleanups.values());
    for (CacheEntry entry : entries) {
      try {
        entry.cleanup(this, entry.reservation());
      } catch (IOException | RuntimeException ex) {
        if (log.isDebugEnabled()) {
          log.debug(
              "Request cache cleanup still pending after shutdown attempt, directory={}",
              entry.directory());
        }
      }
    }
  }

  private void retryCleanup(CacheEntry entry) {
    try {
      entry.cleanup(this, entry.reservation());
    } catch (IOException | RuntimeException ex) {
      if (log.isDebugEnabled()) {
        log.debug(
            "Request cache cleanup still pending after retry, directory={}", entry.directory());
      }
    }
  }

  void recordCleanupFailure() {
    cleanupFailures.incrementAndGet();
  }

  public Snapshot snapshot() {
    return new Snapshot(
        maxBytes,
        maxRequests,
        reservedBytes.get(),
        activeRequests.get(),
        acquired.get(),
        released.get(),
        rejected.get(),
        cleanupFailures.get());
  }

  @FunctionalInterface
  interface CleanupAction {
    void run() throws IOException;
  }

  private enum CleanupState {
    ACTIVE,
    PENDING,
    CLEANED
  }

  private static final class CacheEntry {

    private final Path directory;
    private final Reservation reservation;
    private final CleanupAction cleanupAction;
    private final ReentrantLock lock = new ReentrantLock();
    private CleanupState state = CleanupState.ACTIVE;

    private CacheEntry(Path directory, Reservation reservation, CleanupAction cleanupAction) {
      this.directory = directory;
      this.reservation = reservation;
      this.cleanupAction = cleanupAction;
    }

    private Path directory() {
      return directory;
    }

    private Reservation reservation() {
      return reservation;
    }

    private boolean cleanup(RequestCacheBudget budget, Reservation requestedReservation)
        throws IOException {
      lock.lock();
      try {
        if (!reservation.equals(requestedReservation)) {
          throw new SystemException(
              SystemErrorCode.ILLEGAL_STATE, "Request cache cleanup reservation does not match");
        }
        if (state == CleanupState.CLEANED) {
          return true;
        }
        try {
          cleanupAction.run();
          state = CleanupState.CLEANED;
          budget.release(reservation);
          budget.activeCaches.remove(directory, this);
          budget.pendingCleanups.remove(directory, this);
          return true;
        } catch (IOException | RuntimeException ex) {
          budget.recordCleanupFailure();
          log.warn("Failed to delete bounded request cache directory {}", directory, ex);
          if (state == CleanupState.ACTIVE) {
            state = CleanupState.PENDING;
            budget.pendingCleanups.put(directory, this);
            budget.activeCaches.remove(directory, this);
          }
          throw ex;
        }
      } finally {
        lock.unlock();
      }
    }
  }

  public static final class Reservation {

    private final long bytes;
    private final java.util.concurrent.atomic.AtomicBoolean released =
        new java.util.concurrent.atomic.AtomicBoolean();

    Reservation(long bytes) {
      this.bytes = bytes;
    }

    public long bytes() {
      return bytes;
    }

    boolean markReleased() {
      return released.compareAndSet(false, true);
    }
  }

  public record Snapshot(
      long maxBytes,
      int maxRequests,
      long reservedBytes,
      long activeRequests,
      long acquired,
      long released,
      long rejected,
      long cleanupFailures) {}

  public static final class RequestCacheBudgetExceededException extends SystemException {

    RequestCacheBudgetExceededException() {
      super(SystemErrorCode.SERVICE_UNAVAILABLE, "Request cache disk budget exhausted");
    }
  }
}
