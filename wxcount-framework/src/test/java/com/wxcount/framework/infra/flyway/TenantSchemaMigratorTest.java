/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.infra.flyway;

import com.wxcount.framework.tenant.routing.SharedDataSourceProperties;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TenantSchemaMigratorTest {

  private DataSource sharedDataSource;
  private TenantFlywayMigrator tenantFlywayMigrator;

  @BeforeEach
  void setUp() {
    sharedDataSource = mock(DataSource.class);
    tenantFlywayMigrator = mock(TenantFlywayMigrator.class);
  }

  @Test
  @DisplayName(
      "migrateAllTenants: multiple schemas -> all migrated, tenant_ prefix stripped correctly")
  void migrateAllTenants_callsMigrateForEachSchema_andStripsPrefix() {
    TenantSchemaMigrator migrator =
        newMigratorWithSchemas(Arrays.asList("tenant_guolian", "tenant_minsheng"));

    migrator.migrateAllTenants();

    verify(tenantFlywayMigrator).migrate("guolian", "tenant_guolian");
    verify(tenantFlywayMigrator).migrate("minsheng", "tenant_minsheng");
  }

  @Test
  @DisplayName(
      "migrateAllTenants: schema without tenant_ prefix -> tenantCode = entire schema name")
  void migrateAllTenants_schemaWithoutPrefix_usesEntireSchemaAsCode() {
    TenantSchemaMigrator migrator =
        newMigratorWithSchemas(Collections.singletonList("custom_schema"));

    migrator.migrateAllTenants();

    verify(tenantFlywayMigrator).migrate("custom_schema", "custom_schema");
  }

  @Test
  @DisplayName(
      "migrateAllTenants: empty table -> TenantFlywayMigrator not invoked (idempotent no-op migration)")
  void migrateAllTenants_emptyList_doesNotInvokeMigrator() {
    TenantSchemaMigrator migrator = newMigratorWithSchemas(Collections.emptyList());

    migrator.migrateAllTenants();

    verify(tenantFlywayMigrator, never())
        .migrate(ArgumentMatchers.anyString(), ArgumentMatchers.anyString());
  }

  @Test
  @DisplayName(
      "migrateAllTenants: one tenant fails -> other tenants still run, no exception blocks startup (fail-soft)")
  void migrateAllTenants_oneFails_otherSucceeds_doesNotThrow() {
    TenantSchemaMigrator migrator = newMigratorWithSchemas(Arrays.asList("tenant_a", "tenant_b"));
    doThrow(new RuntimeException("simulated fail"))
        .when(tenantFlywayMigrator)
        .migrate("a", "tenant_a");
    when(tenantFlywayMigrator.migrate("b", "tenant_b")).thenReturn(null);

    migrator.migrateAllTenants();

    verify(tenantFlywayMigrator).migrate("a", "tenant_a");
    verify(tenantFlywayMigrator).migrate("b", "tenant_b");
    verify(tenantFlywayMigrator, times(2))
        .migrate(ArgumentMatchers.anyString(), ArgumentMatchers.anyString());
  }

  private TenantSchemaMigrator newMigratorWithSchemas(List<String> schemas) {
    TenantSchemaMigrator base =
        new TenantSchemaMigrator(
            sharedDataSource, tenantFlywayMigrator, new SharedDataSourceProperties());
    TenantSchemaMigrator spyMigrator = spy(base);
    doReturn(schemas).when(spyMigrator).loadActiveTenantSchemas();
    return spyMigrator;
  }
}
