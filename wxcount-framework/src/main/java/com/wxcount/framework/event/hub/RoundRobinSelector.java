/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class RoundRobinSelector implements UnicastSelector {

  private final AtomicInteger counter = new AtomicInteger(0);

  @Override
  public SubscriberRegistration select(
      List<SubscriberRegistration> subscribers, DomainEventDef def) {
    int idx = Math.abs(counter.getAndIncrement()) % subscribers.size();
    return subscribers.get(idx);
  }
}
