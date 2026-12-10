/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import java.util.List;

public class CompositeUnicastSelector implements UnicastSelector {

  private final SoleSelector soleSelector;
  private final RoundRobinSelector roundRobinSelector;
  private final PrioritySelector prioritySelector;

  public CompositeUnicastSelector(
      SoleSelector soleSelector,
      RoundRobinSelector roundRobinSelector,
      PrioritySelector prioritySelector) {
    this.soleSelector = soleSelector;
    this.roundRobinSelector = roundRobinSelector;
    this.prioritySelector = prioritySelector;
  }

  @Override
  public SubscriberRegistration select(
      List<SubscriberRegistration> subscribers, DomainEventDef def) {
    return switch (def.unicast()) {
      case SOLE -> soleSelector.select(subscribers, def);
      case ROUND_ROBIN -> roundRobinSelector.select(subscribers, def);
      case PRIORITY -> prioritySelector.select(subscribers, def);
    };
  }
}
