/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.tenant.routing;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SharedDataSourceConfig - 条件装配")
class SharedDataSourceConfigTest {

  @Test
  @DisplayName(
      "wxcount.tenant.routing.enabled=false → 不装配 sharedDataSource / tenantRoutingDataSource")
  void disabled_noDataSourceBeans() {
    new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(SharedDataSourceConfig.class))
        .withPropertyValues("wxcount.tenant.routing.enabled=false")
        .run(
            ctx -> {
              assertThat(ctx).doesNotHaveBean("sharedDataSource");
              assertThat(ctx).doesNotHaveBean("tenantRoutingDataSource");
            });
  }

  @Test
  @DisplayName("enabled=false 时即便提供了 datasource 属性也不装配（条件优先于属性）")
  void disabled_evenWithDatasourceProps() {
    new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(SharedDataSourceConfig.class))
        .withPropertyValues(
            "wxcount.tenant.routing.enabled=false",
            "wxcount.datasource.shared.url=jdbc:postgresql://localhost:5432/wxcount",
            "wxcount.datasource.shared.username=wxcount_app",
            "wxcount.datasource.shared.password=secret")
        .run(
            ctx -> {
              assertThat(ctx).doesNotHaveBean("sharedDataSource");
              assertThat(ctx).doesNotHaveBean("tenantRoutingDataSource");
            });
  }
}
