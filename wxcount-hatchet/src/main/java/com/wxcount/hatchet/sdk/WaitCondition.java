/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.time.Duration;
import java.time.Instant;

public record WaitCondition(Type type, Instant deadline, String eventKey, Duration duration) {

  public static WaitCondition sleep(Instant deadline) {
    if (deadline == null) {
      throw new HatchetArgumentException("deadline must not be null");
    }
    if (!deadline.isAfter(Instant.now())) {
      throw new HatchetArgumentException("deadline must be in the future but got " + deadline);
    }
    Duration duration = Duration.between(Instant.now(), deadline);
    if (duration.isNegative() || duration.isZero()) {
      duration = Duration.ZERO;
    }
    return new WaitCondition(Type.SLEEP, deadline, null, duration);
  }

  public static WaitCondition sleepFor(Duration duration) {
    if (duration == null) {
      throw new HatchetArgumentException("duration must not be null");
    }
    if (duration.isNegative() || duration.isZero()) {
      throw new HatchetArgumentException("duration must be positive but got " + duration);
    }
    Instant deadline = Instant.now().plus(duration);
    return new WaitCondition(Type.SLEEP, deadline, null, duration);
  }

  public static WaitCondition event(String eventKey) {
    if (eventKey == null || eventKey.isBlank()) {
      throw new HatchetArgumentException("eventKey must not be null or blank");
    }
    return new WaitCondition(Type.EVENT, null, eventKey, null);
  }

  public enum Type {

    SLEEP,

    EVENT
  }

  @Override
  public String toString() {
    if (type == Type.SLEEP) {
      return "Sleep[deadline=" + deadline + ", duration=" + duration + "]";
    }
    return "Event[key=" + eventKey + "]";
  }
}
