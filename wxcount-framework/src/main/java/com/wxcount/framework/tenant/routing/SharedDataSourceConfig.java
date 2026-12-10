/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.routing;

import com.wxcount.framework.infra.flyway.SharedMigrationException;
import com.wxcount.framework.tenant.TenantContext;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration
@ConditionalOnClass(Flyway.class)
@ConditionalOnProperty(
    prefix = "wxcount.tenant.routing",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
@EnableConfigurationProperties(SharedDataSourceProperties.class)
@Slf4j
public class SharedDataSourceConfig {

  private static final String SHARED_MIGRATION_LOCATION = "classpath:db/migration/shared";

  @Bean(name = "sharedDataSource")
  public DataSource sharedDataSource(SharedDataSourceProperties props) {
    HikariConfig config = buildHikariConfig(props, "shared");
    config.setConnectionInitSql("SET search_path TO " + props.getSchema() + ", public");
    HikariDataSource ds = new HikariDataSource(config);

    if (props.isSkipMigration()) {
      log.info(
          "shared migration skipped (wxcount.datasource.shared.skip-migration=true), schema={}",
          props.getSchema());
    } else {
      runSharedMigration(ds, props.getSchema(), props.isBaselineOnMigrate());
    }

    log.info(
        "sharedDataSource initialized: url={} poolSize={} schema={} skipMigration={}",
        props.getUrl(),
        props.getMaximumPoolSize(),
        props.getSchema(),
        props.isSkipMigration());
    return ds;
  }

  @Bean(name = "tenantRoutingDataSource")
  @Primary
  public DataSource tenantRoutingDataSource(
      TenantDataSourceLookup lookup, TenantContext tenantContext) {

    log.info("[tenantRoutingDataSource] Step 1: calling lookup.loadAll()");
    lookup.loadAll();
    log.info("[tenantRoutingDataSource] Step 2: constructing TenantRoutingDataSource");

    TenantRoutingDataSource routingDs = new TenantRoutingDataSource(tenantContext, lookup);
    log.info("[tenantRoutingDataSource] Step 3: calling routingDs.refreshTargetDataSources()");

    routingDs.refreshTargetDataSources();
    log.info("[tenantRoutingDataSource] Step 4: initialization complete, returning routingDs");
    return routingDs;
  }

  private static void runSharedMigration(DataSource ds, String schema, boolean baselineOnMigrate) {
    try {

      Flyway.configure()
          .dataSource(ds)
          .locations(SHARED_MIGRATION_LOCATION)
          .defaultSchema(schema)

          .baselineOnMigrate(baselineOnMigrate)
          .load()
          .migrate();
    } catch (FlywayException e) {
      throw new SharedMigrationException(
          "Flyway shared migration failed: locations="
              + SHARED_MIGRATION_LOCATION
              + ", defaultSchema="
              + schema,
          e);
    }
  }

  private static HikariConfig buildHikariConfig(
      SharedDataSourceProperties props, String poolSuffix) {
    HikariConfig config = new HikariConfig();
    config.setPoolName("shared-" + poolSuffix);
    config.setJdbcUrl(props.getUrl());
    config.setUsername(props.getUsername());
    config.setPassword(props.getPassword());
    config.setDriverClassName(props.getDriverClassName());
    config.setMaximumPoolSize(props.getMaximumPoolSize());
    config.setMinimumIdle(props.getMinimumIdle());
    config.setConnectionTimeout(props.getConnectionTimeout());
    config.setIdleTimeout(props.getIdleTimeout());
    config.setMaxLifetime(props.getMaxLifetime());
    return config;
  }
}
