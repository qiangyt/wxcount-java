/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

public record DomainEventDef(
    String key,
    EventScope scope,
    EventCast cast,
    UnicastStrategy unicast,
    boolean durable,
    boolean afterCommit) {

  public static DomainEventDef defaultFor(Class<?> eventClass) {

    String simpleName = eventClass.getSimpleName();
    String defaultKey = simpleName.toLowerCase(java.util.Locale.ROOT).replace('_', '-');
    return new DomainEventDef(
        defaultKey, EventScope.IN_PROCESS, EventCast.MULTICAST, UnicastStrategy.SOLE, false, true);
  }
}
