/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.time.Duration;
import java.util.Objects;

public record EvictionPolicy(Duration ttl, boolean allowCapacityEviction, int priority) {

  private static final Duration DEFAULT_TTL = Duration.ofMinutes(15);

  private static final boolean DEFAULT_ALLOW_CAPACITY_EVICTION = true;

  private static final int DEFAULT_PRIORITY = 0;

  public EvictionPolicy {
    Objects.requireNonNull(ttl, "ttl must not be null");
    if (ttl.isNegative() || ttl.isZero()) {
      throw new HatchetArgumentException("ttl must be positive, got: " + ttl);
    }
    if (priority < 0) {
      throw new HatchetArgumentException("priority must be >= 0, got: " + priority);
    }
  }

  public static EvictionPolicy defaultPolicy() {
    return new EvictionPolicy(DEFAULT_TTL, DEFAULT_ALLOW_CAPACITY_EVICTION, DEFAULT_PRIORITY);
  }

  public static Builder builder() {
    return new Builder();
  }

  public static final class Builder {
    private Duration ttl = DEFAULT_TTL;
    private boolean allowCapacityEviction = DEFAULT_ALLOW_CAPACITY_EVICTION;
    private int priority = DEFAULT_PRIORITY;

    private Builder() {}

    public Builder ttl(Duration ttl) {
      this.ttl = ttl;
      return this;
    }

    public Builder allowCapacityEviction(boolean allowCapacityEviction) {
      this.allowCapacityEviction = allowCapacityEviction;
      return this;
    }

    public Builder priority(int priority) {
      this.priority = priority;
      return this;
    }

    public EvictionPolicy build() {
      return new EvictionPolicy(ttl, allowCapacityEviction, priority);
    }
  }
}
