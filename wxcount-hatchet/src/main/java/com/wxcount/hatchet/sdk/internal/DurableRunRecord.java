/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.EvictionPolicy;
import java.time.Instant;
import java.util.Objects;

@SuppressWarnings(
    "PMD.AvoidSynchronizedStatement")

public final class DurableRunRecord {

  private final Instant registeredAt;
  private final EvictionPolicy evictionPolicy;
  private final String key;
  private final String durableTaskExternalId;
  private final int invocationCount;

  private int waitCount;
  private Instant waitingSince;
  private String waitKind;
  private String waitResourceId;
  private String evictionReason;

  DurableRunRecord(
      String key,
      String durableTaskExternalId,
      int invocationCount,
      Instant registeredAt,
      EvictionPolicy evictionPolicy) {
    this.key = Objects.requireNonNull(key, "key must not be null");
    this.durableTaskExternalId =
        Objects.requireNonNull(durableTaskExternalId, "durableTaskExternalId must not be null");
    this.invocationCount = invocationCount;
    this.registeredAt = Objects.requireNonNull(registeredAt, "registeredAt must not be null");
    this.evictionPolicy = Objects.requireNonNull(evictionPolicy, "evictionPolicy must not be null");

  }

  public String key() {
    return key;
  }

  public String durableTaskExternalId() {
    return durableTaskExternalId;
  }

  public int invocationCount() {
    return invocationCount;
  }

  public Instant registeredAt() {
    return registeredAt;
  }

  public EvictionPolicy evictionPolicy() {
    return evictionPolicy;
  }

  public int waitCount() {
    synchronized (this) {
      return waitCount;
    }
  }

  public Instant waitingSince() {
    synchronized (this) {
      return waitingSince;
    }
  }

  public String waitKind() {
    synchronized (this) {
      return waitKind;
    }
  }

  public String waitResourceId() {
    synchronized (this) {
      return waitResourceId;
    }
  }

  public String evictionReason() {
    synchronized (this) {
      return evictionReason;
    }
  }

  public boolean isWaiting() {
    synchronized (this) {
      return waitCount > 0;
    }
  }

  void markWaiting(Instant now, String waitKind, String resourceId) {
    synchronized (this) {
      this.waitCount++;
      if (this.waitCount == 1) {

        this.waitingSince = Objects.requireNonNull(now, "now must not be null");
      }
      this.waitKind = waitKind;
      this.waitResourceId = resourceId;
    }
  }

  @SuppressWarnings("PMD.NullAssignment")
  void markActive(Instant now) {
    synchronized (this) {
      if (this.waitCount <= 0) {

        this.waitCount = 0;
        return;
      }
      this.waitCount--;
      if (this.waitCount == 0) {
        this.waitingSince = null;
        this.waitKind = null;
        this.waitResourceId = null;
      }
    }
  }

  void setEvictionReason(String evictionReason) {
    synchronized (this) {
      this.evictionReason = evictionReason;
    }
  }
}
