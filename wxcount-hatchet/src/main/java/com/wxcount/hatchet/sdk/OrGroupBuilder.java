/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class OrGroupBuilder {

  private final DurableWaitChannel channel;
  private final List<WaitCondition> conditions = new ArrayList<>();

  OrGroupBuilder(DurableWaitChannel channel) {
    this.channel = channel;
  }

  public OrGroupBuilder sleepFor(Duration duration) {
    if (duration == null) {
      throw new HatchetArgumentException("duration must not be null");
    }
    if (duration.isNegative() || duration.isZero()) {
      throw new HatchetArgumentException("duration must be positive but got " + duration);
    }
    conditions.add(WaitCondition.sleepFor(duration));
    return this;
  }

  public OrGroupBuilder sleepUntil(Instant deadline) {
    if (deadline == null) {
      throw new HatchetArgumentException("deadline must not be null");
    }
    conditions.add(WaitCondition.sleep(deadline));
    return this;
  }

  public OrGroupBuilder waitForEvent(String eventKey) {
    conditions.add(WaitCondition.event(eventKey));
    return this;
  }

  public OrGroupBuilder or() {
    return this;
  }

  public WaitResult join() {
    if (conditions.isEmpty()) {
      throw new HatchetArgumentException("at least one condition must be specified before join()");
    }
    return channel.waitFor(conditions);
  }
}
