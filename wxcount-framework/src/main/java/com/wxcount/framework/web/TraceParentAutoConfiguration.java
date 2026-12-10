/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import jakarta.servlet.DispatcherType;
import java.util.EnumSet;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnClass(TraceParentResponseFilter.class)
public class TraceParentAutoConfiguration {

  public static final int ORDER = -98;

  @Bean
  public FilterRegistrationBean<TraceParentResponseFilter> traceParentResponseFilter() {
    TraceParentResponseFilter filter = new TraceParentResponseFilter();
    FilterRegistrationBean<TraceParentResponseFilter> registration = new FilterRegistrationBean<>();
    registration.setFilter(filter);
    registration.setOrder(ORDER);
    registration.addUrlPatterns("/*");
    registration.setDispatcherTypes(EnumSet.of(DispatcherType.REQUEST));
    return registration;
  }
}
