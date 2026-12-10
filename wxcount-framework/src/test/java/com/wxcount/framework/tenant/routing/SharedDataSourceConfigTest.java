/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.routing;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SharedDataSourceConfig - conditional assembly")
class SharedDataSourceConfigTest {

  @Test
  @DisplayName(
      "wxcount.tenant.routing.enabled=false -> sharedDataSource / tenantRoutingDataSource not assembled")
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
  @DisplayName(
      "enabled=false does not assemble even when datasource properties are provided (condition takes priority over properties)")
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
