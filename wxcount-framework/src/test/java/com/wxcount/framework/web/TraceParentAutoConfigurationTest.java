/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import jakarta.servlet.DispatcherType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TraceParentAutoConfiguration")
class TraceParentAutoConfigurationTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(TraceParentAutoConfiguration.class));

  @Test
  @DisplayName("traceParentResponseFilter bean assembled unconditionally")
  void assemblesFilterBean() {
    runner.run(ctx -> assertThat(ctx).hasBean("traceParentResponseFilter"));
  }

  @Test
  @DisplayName("filter registration: order=-98 + urlPatterns=/* + dispatcherTypes REQUEST only")
  @SuppressWarnings("unchecked")
  void filterRegistration_contract() {
    runner.run(
        ctx -> {
          FilterRegistrationBean<TraceParentResponseFilter> registration =
              (FilterRegistrationBean<TraceParentResponseFilter>)
                  ctx.getBean("traceParentResponseFilter");
          assertThat(registration.getOrder()).isEqualTo(TraceParentAutoConfiguration.ORDER);
          assertThat(registration.getOrder()).isEqualTo(-98);
          assertThat(registration.getUrlPatterns()).containsExactly("/*");
          assertThat(registration.determineDispatcherTypes())
              .containsExactly(DispatcherType.REQUEST);
          assertThat(registration.getFilter()).isInstanceOf(TraceParentResponseFilter.class);
        });
  }
}
