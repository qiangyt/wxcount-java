/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.flyway;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.wxcount.framework.tenant.routing.TenantDirectoryPort;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TenantSchemaMigratorTest {

  private TenantFlywayMigrator tenantFlywayMigrator;

  @BeforeEach
  void setUp() {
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

  @Test
  @DisplayName(
      "migrateAllTenants: null/blank db_schema rows -> skipped with log, valid row migrated, no exception")
  void migrateAllTenants_nullOrBlankSchema_skipsRowAndMigratesValid() {
    Logger logger = (Logger) LoggerFactory.getLogger(TenantSchemaMigrator.class);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    try {

      TenantSchemaMigrator migrator =
          newMigratorWithSchemas(Arrays.asList(null, "tenant_ok", "", "  "));

      assertDoesNotThrow(migrator::migrateAllTenants);

      verify(tenantFlywayMigrator).migrate("ok", "tenant_ok");
      verify(tenantFlywayMigrator, times(1))
          .migrate(ArgumentMatchers.anyString(), ArgumentMatchers.anyString());
      long skipLogs =
          appender.list.stream()
              .map(ILoggingEvent::getFormattedMessage)
              .filter(m -> m.contains("skipped") && m.contains("db_schema"))
              .count();
      assertTrue(
          skipLogs >= 3,
          "expected skip log for each null/blank db_schema row, got: "
              + appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList());
    } finally {
      logger.detachAppender(appender);
    }
  }

  @Test
  @DisplayName(
      "loadActiveTenantSchemas: port supplies routable tenants -> takes db_schema column, NULL elements skipped and warn logged")
  void loadActiveTenantSchemas_portSuppliesTenants_mapsDbSchemaFiltersNull() {
    Logger logger = (Logger) LoggerFactory.getLogger(TenantSchemaMigrator.class);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    try {
      TenantSchemaMigrator migrator =
          new TenantSchemaMigrator(
              tenantFlywayMigrator,
              providerOf(
                  () ->
                      List.of(
                          new TenantDirectoryPort.RoutableTenant("acme", "tenant_acme"),
                          new TenantDirectoryPort.RoutableTenant("guolian", "tenant_guolian"),
                          new TenantDirectoryPort.RoutableTenant("nulled", null))));

      List<String> schemas = migrator.loadActiveTenantSchemas();

      assertEquals(List.of("tenant_acme", "tenant_guolian"), schemas);
      assertTrue(
          appender.list.stream()
              .map(ILoggingEvent::getFormattedMessage)
              .anyMatch(m -> m.contains("null db_schema") && m.contains("nulled")),
          "rows with NULL db_schema should warn-log with tenant code, not silently: "
              + appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList());
    } finally {
      logger.detachAppender(appender);
    }
  }

  @Test
  @DisplayName(
      "loadActiveTenantSchemas: port absent -> empty list + warn logged (no fail-fast, startup not blocked)")
  void loadActiveTenantSchemas_portAbsent_returnsEmptyAndWarns() {
    Logger logger = (Logger) LoggerFactory.getLogger(TenantSchemaMigrator.class);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    try {
      TenantSchemaMigrator migrator =
          new TenantSchemaMigrator(tenantFlywayMigrator, providerOf(null));

      List<String> schemas = migrator.loadActiveTenantSchemas();

      assertTrue(schemas.isEmpty(), "absent port should be treated as an empty list");
      verify(tenantFlywayMigrator, never())
          .migrate(ArgumentMatchers.anyString(), ArgumentMatchers.anyString());
      assertTrue(
          appender.list.stream()
              .map(ILoggingEvent::getFormattedMessage)
              .anyMatch(m -> m.contains("TenantDirectoryPort") && m.contains("absent")),
          "absent port should warn-log, not silently: "
              + appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList());
    } finally {
      logger.detachAppender(appender);
    }
  }

  private TenantSchemaMigrator newMigratorWithSchemas(List<String> schemas) {
    TenantSchemaMigrator base =
        new TenantSchemaMigrator(tenantFlywayMigrator, providerOf(List::of));
    TenantSchemaMigrator spyMigrator = spy(base);
    doReturn(schemas).when(spyMigrator).loadActiveTenantSchemas();
    return spyMigrator;
  }

  private static ObjectProvider<TenantDirectoryPort> providerOf(TenantDirectoryPort port) {
    ObjectProvider<TenantDirectoryPort> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(port);
    return provider;
  }
}
