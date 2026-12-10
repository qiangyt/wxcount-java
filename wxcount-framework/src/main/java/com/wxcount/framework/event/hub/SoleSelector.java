/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import java.util.List;

public class SoleSelector implements UnicastSelector {

  @Override
  public SubscriberRegistration select(
      List<SubscriberRegistration> subscribers, DomainEventDef def) {

    return subscribers.get(0);
  }
}
