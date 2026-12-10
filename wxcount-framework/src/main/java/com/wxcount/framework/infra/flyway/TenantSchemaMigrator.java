/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.flyway;

import com.wxcount.framework.tenant.routing.SharedDataSourceConfig;
import com.wxcount.framework.tenant.routing.TenantDirectoryPort;
import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.DependsOn;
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

  private final TenantFlywayMigrator tenantFlywayMigrator;

  private final TenantDirectoryPort tenantDirectoryPort;

  public TenantSchemaMigrator(
      TenantFlywayMigrator tenantFlywayMigrator,
      ObjectProvider<TenantDirectoryPort> tenantDirectoryPortProvider) {
    this.tenantFlywayMigrator = tenantFlywayMigrator;

    this.tenantDirectoryPort =
        Optional.ofNullable(tenantDirectoryPortProvider)
            .map(ObjectProvider::getIfAvailable)
            .orElse(null);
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
    if (tenantDirectoryPort == null) {
      log.warn(
          "TenantSchemaMigrator: TenantDirectoryPort bean absent — no tenant schema will be"
              + " migrated on startup (register a TenantDirectoryPort implementation supplying the"
              + " routable tenant directory)");
      return List.of();
    }
    List<String> schemas = new ArrayList<>();
    for (TenantDirectoryPort.RoutableTenant tenant : tenantDirectoryPort.listRoutableTenants()) {

      if (tenant.dbSchema() == null) {
        log.warn(
            "TenantSchemaMigrator: skip routable tenant with null db_schema: code={}",
            tenant.code());
        continue;
      }
      schemas.add(tenant.dbSchema());
    }
    return List.copyOf(schemas);
  }
}
