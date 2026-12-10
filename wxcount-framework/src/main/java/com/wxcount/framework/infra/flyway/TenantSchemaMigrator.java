/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.infra.flyway;

import com.wxcount.framework.tenant.routing.SharedDataSourceProperties;
import jakarta.annotation.PostConstruct;
import java.util.List;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.DependsOn;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component

@ConditionalOnClass(Flyway.class)
@ConditionalOnProperty(
    prefix = "wxcount.tenant.routing",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
@DependsOn("sharedDataSource")
@Slf4j
public class TenantSchemaMigrator {

  private final String selectActiveTenantSchemasSql;

  private final JdbcTemplate sharedJdbc;
  private final TenantFlywayMigrator tenantFlywayMigrator;

  public TenantSchemaMigrator(
      @Qualifier("sharedDataSource") DataSource sharedDataSource,
      TenantFlywayMigrator tenantFlywayMigrator,
      SharedDataSourceProperties sharedProps) {
    this.sharedJdbc = new JdbcTemplate(sharedDataSource);
    this.tenantFlywayMigrator = tenantFlywayMigrator;
    this.selectActiveTenantSchemasSql =
        "SELECT i.db_schema FROM "
            + sharedProps.getSchema()
            + ".plt_tenant t JOIN "
            + sharedProps.getSchema()
            + ".tangka_infra_location i ON i.tenant_id = t.code WHERE t.status = 'active'";
  }

  @PostConstruct
  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  public void migrateAllTenants() {
    List<String> schemas = loadActiveTenantSchemas();
    if (schemas.isEmpty()) {
      log.info("TenantSchemaMigrator: no active tenant to migrate on startup");
      return;
    }
    log.info(
        "TenantSchemaMigrator: found {} active tenant(s) to migrate on startup", schemas.size());
    for (String schema : schemas) {

      if (schema == null || schema.isBlank()) {
        log.info(
            "TenantSchemaMigrator: skipped tenant row with null/blank db_schema (raw={})", schema);
        continue;
      }
      try {

        String tenantCode =
            schema.startsWith("tenant_") ? schema.substring("tenant_".length()) : schema;
        tenantFlywayMigrator.migrate(tenantCode, schema);
        log.info("TenantSchemaMigrator: migrated tenant schema {}", schema);
      } catch (Exception e) {

        log.error("TenantSchemaMigrator: failed to migrate tenant schema {}", schema, e);
      }
    }
  }

  protected List<String> loadActiveTenantSchemas() {
    return sharedJdbc.queryForList(selectActiveTenantSchemasSql, String.class);
  }
}
