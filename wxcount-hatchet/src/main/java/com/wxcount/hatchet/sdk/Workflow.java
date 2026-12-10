/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Workflow {

  String name();

  String version();

  String cron() default "";

  String[] events() default {};

  String onFailureStep() default "";

  long evictionTtlSeconds() default 900L;

  boolean allowCapacityEviction() default true;

  int evictionPriority() default 0;
}
