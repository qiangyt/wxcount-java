/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.routing;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "wxcount.datasource.shared")
public class SharedDataSourceProperties {

  private String url;

  private String username;

  private String password;

  private String driverClassName = "org.postgresql.Driver";

  private int maximumPoolSize = 10;

  private int minimumIdle = 2;

  private long connectionTimeout = 30_000;

  private long idleTimeout = 600_000;

  private long maxLifetime = 1_800_000;

  private boolean skipMigration;

  private String schema = "shared";

  private boolean baselineOnMigrate;
}
