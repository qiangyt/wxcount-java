/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import java.util.Comparator;
import java.util.List;

public class PrioritySelector implements UnicastSelector {

  @Override
  public SubscriberRegistration select(
      List<SubscriberRegistration> subscribers, DomainEventDef def) {
    return subscribers.stream()
        .max(Comparator.comparingInt(SubscriberRegistration::priority))
        .orElseThrow();
  }
}
