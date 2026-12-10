/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.routing;

import com.wxcount.framework.tenant.TenantContext;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;

@Slf4j
public class TenantRoutingDataSource extends AbstractRoutingDataSource {

  private final TenantContext tenantContext;
  private final TenantDataSourceLookup lookup;

  public TenantRoutingDataSource(TenantContext tenantContext, TenantDataSourceLookup lookup) {
    this.tenantContext = tenantContext;
    this.lookup = lookup;

    log.info(
        "TenantRoutingDataSource initialized: delegates to TenantDataSourceLookup (dynamic, transaction-aware)");
  }

  @Override
  protected Object determineCurrentLookupKey() {
    return tenantContext.getCurrentTenantCode();
  }

  public void refreshTargetDataSources() {

    @SuppressWarnings("PMD.UseConcurrentHashMap")
    Map<Object, Object> newTargetDataSources = new HashMap<>();
    for (Map.Entry<String, DataSource> entry : lookup.getAllTargetDataSources().entrySet()) {
      newTargetDataSources.put(entry.getKey(), entry.getValue());
    }
    setTargetDataSources(newTargetDataSources);
    setDefaultTargetDataSource(null);
    afterPropertiesSet();
    log.info(
        "TenantRoutingDataSource targetDataSources refreshed: tenants={}",
        newTargetDataSources.keySet());
  }

  @Override
  public Connection getConnection() throws SQLException {

    tenantContext.getCurrentTenantCode();

    return lookup.getDataSource(tenantContext.getCurrentTenantCode()).getConnection();
  }

  @Override
  public Connection getConnection(String username, String password) throws SQLException {

    tenantContext.getCurrentTenantCode();

    return lookup
        .getDataSource(tenantContext.getCurrentTenantCode())
        .getConnection(username, password);
  }
}
