/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class TenantContextConfigurationTest {

  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(TenantContextConfiguration.class));

  @Test
  @DisplayName(
      "assembles bean named threadLocalTenantContext, exposed as the TenantContext interface")
  void shouldAssembleThreadLocalTenantContextBean() {
    contextRunner.run(
        context -> {
          assertThat(context).hasBean("threadLocalTenantContext");
          assertThat(context).hasSingleBean(TenantContext.class);
          assertThat(context.getBean("threadLocalTenantContext"))
              .isInstanceOf(ThreadLocalTenantContext.class);
        });
  }

  @Test
  @DisplayName(
      "threadLocalTenantContext is a singleton: two lookups by name return the same instance")
  void threadLocalTenantContextIsSingleton() {
    contextRunner.run(
        context -> {
          TenantContext first = context.getBean("threadLocalTenantContext", TenantContext.class);
          TenantContext second = context.getBean("threadLocalTenantContext", TenantContext.class);

          assertThat(first)
              .isSameAs(second);
        });
  }
}
