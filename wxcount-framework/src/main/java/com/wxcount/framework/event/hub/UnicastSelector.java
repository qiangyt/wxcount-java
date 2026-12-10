/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.event.hub;

import java.util.List;

public interface UnicastSelector {

  SubscriberRegistration select(List<SubscriberRegistration> subscribers, DomainEventDef def);
}
