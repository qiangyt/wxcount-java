/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface DomainEvent {

  String key();

  EventScope scope() default EventScope.IN_PROCESS;

  EventCast cast() default EventCast.MULTICAST;

  UnicastStrategy unicast() default UnicastStrategy.SOLE;

  boolean durable() default false;

  boolean afterCommit() default true;
}
