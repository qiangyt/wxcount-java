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

@DisplayName("TenantAutoConfiguration - conditional assembly")
class TenantAutoConfigurationTest {

  @Test
  @DisplayName("wxcount.tenant.routing.enabled=false -> tenantResolverFilter not assembled")
  void disabled_noFilterBean() {
    new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(TenantAutoConfiguration.class))
        .withPropertyValues("wxcount.tenant.routing.enabled=false")
        .run(ctx -> assertThat(ctx).doesNotHaveBean("tenantResolverFilter"));
  }
}
