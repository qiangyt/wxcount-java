/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.flyway;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.framework.tenant.TenantErrorCode;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.output.MigrateResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnClass(Flyway.class)
@ConditionalOnProperty(
    prefix = "wxcount.tenant.routing",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
public class TenantFlywayMigrator {

  private static final String TENANT_MIGRATION_LOCATION = "classpath:db/migration/tenant";

  private final DataSource dataSource;

  @Autowired
  public TenantFlywayMigrator(@Qualifier("sharedDataSource") DataSource dataSource) {
    this.dataSource = dataSource;
  }

  @SuppressWarnings("PMD.CyclomaticComplexity")
  public MigrateResult migrate(String tenantCode, String dbSchema) {
    if (tenantCode == null || tenantCode.isBlank()) {
      throw new BadRequestException(TenantErrorCode.TENANT_CODE_REQUIRED);
    }
    if (dbSchema == null || dbSchema.isBlank()) {
      throw new BadRequestException(TenantErrorCode.DB_SCHEMA_REQUIRED);
    }

    try {
      ensureSchemaExists(dbSchema);
    } catch (SQLException e) {
      throw new TenantMigrationException(
          "CREATE SCHEMA failed: tenantCode=" + tenantCode + ", dbSchema=" + dbSchema, e);
    }

    try {
      Flyway flyway =
          Flyway.configure()
              .dataSource(dataSource)
              .locations(TENANT_MIGRATION_LOCATION)
              .defaultSchema(dbSchema)
              .baselineOnMigrate(true)
              .load();
      return flyway.migrate();
    } catch (FlywayException e) {
      throw new TenantMigrationException(
          "Flyway migration failed: tenantCode=" + tenantCode + ", dbSchema=" + dbSchema, e);
    }
  }

  @SuppressFBWarnings("SQL_PREPARED_STATEMENT_GENERATED_FROM_NONCONSTANT_STRING")
  private void ensureSchemaExists(String dbSchema) throws SQLException {
    String sql = "CREATE SCHEMA IF NOT EXISTS " + quoteIdentifier(dbSchema);
    try (Connection conn = dataSource.getConnection();
        PreparedStatement stmt = conn.prepareStatement(sql)) {
      stmt.executeUpdate();
    }
  }

  @SuppressFBWarnings("SQL_PREPARED_STATEMENT_GENERATED_FROM_NONCONSTANT_STRING")
  public void dropSchema(String dbSchema) {
    if (dbSchema == null || dbSchema.isBlank()) {
      throw new BadRequestException(TenantErrorCode.DB_SCHEMA_REQUIRED);
    }
    try {
      String sql = "DROP SCHEMA IF EXISTS " + quoteIdentifier(dbSchema) + " CASCADE";
      try (Connection conn = dataSource.getConnection();
          PreparedStatement stmt = conn.prepareStatement(sql)) {
        stmt.executeUpdate();
      }
    } catch (SQLException e) {
      throw new TenantMigrationException("DROP SCHEMA failed: dbSchema=" + dbSchema, e);
    }
  }

  private static String quoteIdentifier(String identifier) {
    if (!identifier.matches("[a-zA-Z][a-zA-Z0-9_]*")) {
      throw new BadRequestException(
          TenantErrorCode.INVALID_SCHEMA_IDENTIFIER, new Object[] {identifier});
    }
    return "\"" + identifier + "\"";
  }
}
