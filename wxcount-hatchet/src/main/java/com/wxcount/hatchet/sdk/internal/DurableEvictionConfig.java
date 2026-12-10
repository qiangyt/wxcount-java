/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import java.time.Duration;
import java.util.Objects;

public record DurableEvictionConfig(
    Duration checkInterval, int reserveSlots, Duration minWaitForCapacityEviction) {

  private static final Duration DEFAULT_CHECK_INTERVAL = Duration.ofSeconds(1);

  private static final int DEFAULT_RESERVE_SLOTS = 0;

  private static final Duration DEFAULT_MIN_WAIT = Duration.ofSeconds(10);

  public DurableEvictionConfig {
    Objects.requireNonNull(checkInterval, "checkInterval must not be null");
    Objects.requireNonNull(
        minWaitForCapacityEviction, "minWaitForCapacityEviction must not be null");
    if (checkInterval.isNegative() || checkInterval.isZero()) {
      throw new HatchetArgumentException("checkInterval must be positive, got: " + checkInterval);
    }
    if (reserveSlots < 0) {
      throw new HatchetArgumentException("reserveSlots must be >= 0, got: " + reserveSlots);
    }
    if (minWaitForCapacityEviction.isNegative()) {
      throw new HatchetArgumentException(
          "minWaitForCapacityEviction must be >= 0, got: " + minWaitForCapacityEviction);
    }
  }

  public static DurableEvictionConfig defaults() {
    return new DurableEvictionConfig(
        DEFAULT_CHECK_INTERVAL, DEFAULT_RESERVE_SLOTS, DEFAULT_MIN_WAIT);
  }
}
