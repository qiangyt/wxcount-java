/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.flyway;

import com.wxcount.common.exception.BadRequestException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TenantFlywayMigratorTest {

  private DataSource ds;
  private TenantFlywayMigrator migrator;

  @BeforeEach
  void setUp() {
    ds = mock(DataSource.class);
    migrator = new TenantFlywayMigrator(ds);
  }

  @Test
  @DisplayName("migrate: tenantCode=null/blank -> 400 TENANT_CODE_REQUIRED")
  void migrate_blankTenantCode_throws() throws SQLException {
    BadRequestException ex =
        assertThrows(BadRequestException.class, () -> migrator.migrate(null, "tenant_x"));
    assertEquals("TENANT-5008", ex.getErrorCode().code());
    ex = assertThrows(BadRequestException.class, () -> migrator.migrate("  ", "tenant_x"));
    assertEquals("TENANT-5008", ex.getErrorCode().code());
    verify(ds, never()).getConnection();
  }

  @Test
  @DisplayName("migrate: dbSchema=blank -> 400 DB_SCHEMA_REQUIRED (covers dbSchema null + blank)")
  void migrate_blankDbSchema_throws() {
    assertThrows(BadRequestException.class, () -> migrator.migrate("x", null));
    assertThrows(BadRequestException.class, () -> migrator.migrate("x", ""));
  }

  @Test
  @DisplayName("migrate: dbSchema contains illegal char (hyphen) -> 400 INVALID_SCHEMA_IDENTIFIER")
  void migrate_invalidSchemaIdentifier_throws() {
    assertThrows(BadRequestException.class, () -> migrator.migrate("x", "bad-name"));
    assertThrows(BadRequestException.class, () -> migrator.migrate("x", "123abc"));
  }

  @Test
  @DisplayName(
      "ensureSchemaExists: CREATE SCHEMA throws SQLException -> wrapped in TenantMigrationException")
  void ensureSchemaExists_swingSqlException_throwsTenantMigration() throws SQLException {
    Connection conn = mock(Connection.class);
    PreparedStatement stmt = mock(PreparedStatement.class);
    when(ds.getConnection()).thenReturn(conn);
    when(conn.prepareStatement(anyString())).thenReturn(stmt);
    when(stmt.executeUpdate()).thenThrow(new SQLException("permission denied"));
    TenantMigrationException ex =
        assertThrows(TenantMigrationException.class, () -> migrator.migrate("x", "valid_name"));
    assertTrue(ex.getMessage().contains("CREATE SCHEMA failed"));
    assertTrue(ex.getMessage().contains("tenantCode=x"));
    assertTrue(ex.getCause() instanceof SQLException);
  }

  @Test
  @DisplayName(
      "ensureSchemaExists: CREATE SCHEMA succeeds -> produces correct SQL (schema wrapped in \"…\")")
  void ensureSchemaExists_success() throws Exception {
    Connection conn = mock(Connection.class);
    PreparedStatement stmt = mock(PreparedStatement.class);
    when(ds.getConnection()).thenReturn(conn);
    when(conn.prepareStatement(anyString())).thenReturn(stmt);
    ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
    try {
      migrator.migrate("x", "abc");
    } catch (Exception ignored) {

      org.slf4j.LoggerFactory.getLogger(TenantFlywayMigratorTest.class)
          .debug("[tenant-flyway] migrate 后续步骤按设计失败（mock 未配置完整链）: {}", ignored.toString());
    }
    verify(conn).prepareStatement(sqlCaptor.capture());
    verify(stmt).executeUpdate();
    verify(stmt, times(1)).executeUpdate();
    assertEquals("CREATE SCHEMA IF NOT EXISTS \"abc\"", sqlCaptor.getValue());
  }

  @Test
  @DisplayName(
      "quoteIdentifier: verify private static method via reflection (valid + invalid identifiers)")
  void quoteIdentifier_validAndInvalid() throws Exception {
    java.lang.reflect.Method m =
        TenantFlywayMigrator.class.getDeclaredMethod("quoteIdentifier", String.class);
    m.setAccessible(true);
    assertEquals("\"abc_123\"", m.invoke(null, "abc_123"));
    assertEquals("\"MySchema\"", m.invoke(null, "MySchema"));
    Throwable ite1 =
        assertThrows(
            java.lang.reflect.InvocationTargetException.class, () -> m.invoke(null, "bad-name"));
    BadRequestException ex1 = (BadRequestException) ite1.getCause();
    assertEquals("TENANT-5005", ex1.getErrorCode().code());
    Throwable ite2 =
        assertThrows(
            java.lang.reflect.InvocationTargetException.class, () -> m.invoke(null, "1abc"));
    BadRequestException ex2 = (BadRequestException) ite2.getCause();
    assertEquals("TENANT-5005", ex2.getErrorCode().code());
  }

  @Test
  @DisplayName(
      "migrate: Flyway.migrate throws after ensureSchemaExists -> wrapped in TenantMigrationException")
  void migrate_flywayFailure_throwsTenantMigration() throws SQLException {
    Connection conn = mock(Connection.class);
    PreparedStatement stmt = mock(PreparedStatement.class);
    when(ds.getConnection()).thenReturn(conn);
    when(conn.prepareStatement(anyString())).thenReturn(stmt);
    when(stmt.executeUpdate()).thenReturn(0);

    when(conn.prepareStatement(anyString())).thenReturn(stmt);
    TenantMigrationException ex =
        assertThrows(TenantMigrationException.class, () -> migrator.migrate("x", "valid_name"));
    assertTrue(ex.getMessage().contains("Flyway migration failed"));
  }

  @Test
  @DisplayName("dropSchema: dbSchema=null -> 400 DB_SCHEMA_REQUIRED")
  void dropSchema_blankDbSchema_throws() throws SQLException {
    assertThrows(BadRequestException.class, () -> migrator.dropSchema(null));
    assertThrows(BadRequestException.class, () -> migrator.dropSchema(""));
    verify(ds, never()).getConnection();
  }

  @Test
  @DisplayName(
      "dropSchema: dbSchema contains illegal char (hyphen) -> 400 INVALID_SCHEMA_IDENTIFIER")
  void dropSchema_invalidSchemaIdentifier_throws() throws SQLException {
    assertThrows(BadRequestException.class, () -> migrator.dropSchema("bad-name"));
    assertThrows(BadRequestException.class, () -> migrator.dropSchema("123abc"));
  }

  @Test
  @DisplayName("dropSchema: DROP SCHEMA succeeds -> produces correct SQL (CASCADE cascade delete)")
  void dropSchema_success() throws Exception {
    Connection conn = mock(Connection.class);
    PreparedStatement stmt = mock(PreparedStatement.class);
    when(ds.getConnection()).thenReturn(conn);
    when(conn.prepareStatement(anyString())).thenReturn(stmt);
    when(stmt.executeUpdate()).thenReturn(0);

    migrator.dropSchema("tenant_test");

    ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
    verify(conn).prepareStatement(sqlCaptor.capture());
    verify(stmt).executeUpdate();
    assertEquals("DROP SCHEMA IF EXISTS \"tenant_test\" CASCADE", sqlCaptor.getValue());
  }

  @Test
  @DisplayName("dropSchema: DROP SCHEMA throws SQLException -> wrapped in TenantMigrationException")
  void dropSchema_sqlException_throwsTenantMigration() throws SQLException {
    Connection conn = mock(Connection.class);
    PreparedStatement stmt = mock(PreparedStatement.class);
    when(ds.getConnection()).thenReturn(conn);
    when(conn.prepareStatement(anyString())).thenReturn(stmt);
    when(stmt.executeUpdate()).thenThrow(new SQLException("permission denied"));

    TenantMigrationException ex =
        assertThrows(TenantMigrationException.class, () -> migrator.dropSchema("tenant_test"));
    assertTrue(ex.getMessage().contains("DROP SCHEMA failed"));
    assertTrue(ex.getCause() instanceof SQLException);
  }
}
