/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.tenant.routing;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.framework.event.EventBroadcaster;
import com.wxcount.framework.tenant.TenantCodePattern;
import com.wxcount.framework.tenant.TenantErrorCode;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
    prefix = "wxcount.tenant.routing",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
@Slf4j
@SuppressWarnings({
  "PMD.DoNotUseThreads",
  "PMD.GodClass",
  "PMD.TooManyMethods",
  "PMD.AvoidSynchronizedAtMethodLevel"
})
public class TenantDataSourceLookup implements DisposableBean {

  private static final String TENANT_STATUS_ACTIVE = "active";

  private static final String TENANT_CHANGED_CHANNEL = "tenant.changed";

  private final JdbcTemplate sharedJdbcTemplate;
  private final DataSource sharedDataSource;
  private final Optional<EventBroadcaster> eventBroadcaster;

  private final String sharedSchema;

  private final Map<String, DataSource> codeToDataSource = new ConcurrentHashMap<>();

  private final Map<String, String> codeToSchema = new ConcurrentHashMap<>();

  private final ExecutorService closeExecutor = createDaemonExecutor("tenant-ds-close");

  public TenantDataSourceLookup(
      @Qualifier("sharedDataSource") DataSource sharedDataSource,
      Optional<EventBroadcaster> eventBroadcaster,
      SharedDataSourceProperties sharedProps) {
    this.sharedDataSource = sharedDataSource;
    this.sharedJdbcTemplate = new JdbcTemplate(sharedDataSource);
    this.eventBroadcaster = eventBroadcaster;
    this.sharedSchema = sharedProps.getSchema();
  }

  @PostConstruct
  public void subscribeTenantChanged() {
    eventBroadcaster.ifPresent(
        broadcaster ->
            broadcaster.subscribeGlobal(
                TENANT_CHANGED_CHANNEL,
                event -> {
                  log.info("Received tenant.changed broadcast, triggering loadAll");
                  loadAll();
                }));
  }

  @SuppressWarnings("PMD.UseConcurrentHashMap")
  public synchronized void loadAll() {
    log.info("[TenantDataSourceLookup] loadAll() called, sharedSchema={}", sharedSchema);
    Map<String, String> schemas = new LinkedHashMap<>();

    sharedJdbcTemplate.query(
        "SELECT t.code, i.db_schema FROM "
            + sharedSchema
            + ".plt_tenant t "
            + "JOIN "
            + sharedSchema
            + ".tangka_infra_location i ON i.tenant_id = t.code "
            + "WHERE t.status = ? AND t.deleted_at IS NULL",
        ps -> ps.setString(1, TENANT_STATUS_ACTIVE),
        rs -> {
          while (rs.next()) {
            readTenantRow(rs, schemas);
          }
          return null;
        });

    log.info(
        "[TenantDataSourceLookup] found {} tenants (plt_tenant ⋈ tangka_infra_location): {}",
        schemas.size(),
        schemas.keySet());

    Set<String> currentCodes = new HashSet<>(codeToSchema.keySet());

    for (String code : currentCodes) {
      if (!schemas.containsKey(code)) {
        unregisterTenant(code);
      }
    }

    for (Map.Entry<String, String> entry : schemas.entrySet()) {
      registerTenant(entry.getKey(), entry.getValue());
    }

    log.info("TenantDataSourceLookup synced {} tenants: {}", schemas.size(), schemas.keySet());
  }

  public synchronized void reload() {
    loadAll();
    eventBroadcaster.ifPresent(b -> b.publishGlobal(TENANT_CHANGED_CHANNEL, null));
  }

  public DataSource registerTenant(String code, String schema) {
    if (!TenantCodePattern.matchesCode(code)) {
      throw new BadRequestException(TenantErrorCode.INVALID_CODE_FORMAT, new Object[] {code});
    }
    if (!TenantCodePattern.matchesSchemaIdentifier(schema)) {
      throw new BadRequestException(
          TenantErrorCode.INVALID_SCHEMA_IDENTIFIER, new Object[] {schema});
    }

    String existingSchema = codeToSchema.get(code);
    if (existingSchema != null && existingSchema.equals(schema)) {
      return codeToDataSource.get(code);
    }
    return replaceTenant(code, schema);
  }

  private DataSource replaceTenant(String code, String schema) {
    DataSource newDs = buildTenantDataSource(schema);
    DataSource oldDs = codeToDataSource.put(code, newDs);
    codeToSchema.put(code, schema);
    if (oldDs != null) {
      log.info(
          "TenantDataSource {} schema changed ({} → {}), closing old pool",
          code,
          codeToSchema.get(code),
          schema);
      asyncClose(oldDs);
    } else {
      log.info("TenantDataSource {} registered (schema={})", code, schema);
    }
    return newDs;
  }

  public void unregisterTenant(String code) {
    DataSource ds = codeToDataSource.remove(code);
    codeToSchema.remove(code);
    if (ds != null) {
      log.info("TenantDataSource {} unregistered, closing pool", code);
      asyncClose(ds);
    }
  }

  @Override
  public void destroy() {
    closeAll();
  }

  @PreDestroy
  public void closeAll() {
    for (String code : new HashSet<>(codeToDataSource.keySet())) {
      DataSource ds = codeToDataSource.remove(code);
      codeToSchema.remove(code);
      closeQuietly(ds);
    }
    closeExecutor.shutdown();
    try {
      if (!closeExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
        closeExecutor.shutdownNow();
      }
    } catch (InterruptedException e) {
      closeExecutor.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }

  @SuppressWarnings({"PMD.GuardLogStatement", "PMD.CloseResource"})
  private void closeQuietly(DataSource ds) {
    if (ds instanceof AutoCloseable ac) {
      try {
        ac.close();
        log.info("Closed tenant DataSource pool");
      } catch (Exception e) {
        log.warn("Failed to close tenant DataSource", e);
      }
    }
  }

  public DataSource getDataSource(String tenantCode) {
    DataSource ds = codeToDataSource.get(tenantCode);
    if (ds == null) {
      throw new InternalErrorException(
          TenantErrorCode.DATASOURCE_NOT_READY,
          "Tenant DataSource not found: tenantCode="
              + tenantCode
              + ", call loadAll() or registerTenant() first");
    }
    return ds;
  }

  public String getDbSchema(String tenantCode) {
    String schema = codeToSchema.get(tenantCode);
    if (schema == null) {
      throw new InternalErrorException(
          TenantErrorCode.DATASOURCE_NOT_READY,
          "Tenant db_schema not found: tenantCode=" + tenantCode);
    }
    return schema;
  }

  public Map<String, DataSource> getAllTargetDataSources() {
    return Collections.unmodifiableMap(new LinkedHashMap<>(codeToDataSource));
  }

  public Map<String, String> getCodeToSchemaView() {
    return Collections.unmodifiableMap(new LinkedHashMap<>(codeToSchema));
  }

  public boolean isRegistered(String tenantCode) {
    return tenantCode != null && codeToDataSource.containsKey(tenantCode);
  }

  @SuppressWarnings({"PMD.CloseResource", "PMD.AvoidCatchingGenericException"})

  @SuppressFBWarnings("RV_RETURN_VALUE_IGNORED_BAD_PRACTICE")
  private void asyncClose(DataSource ds) {
    if (ds instanceof AutoCloseable ac) {
      try {
        closeExecutor.submit(
            () -> {
              try {
                ac.close();
              } catch (Exception e) {
                log.warn("Failed to close tenant DataSource", e);
              }
              return null;
            });
      } catch (RejectedExecutionException e) {
        log.warn("Failed to submit close task, closing synchronously", e);
        try {
          ac.close();
        } catch (Exception ce) {
          log.warn("Failed synchronous close of tenant DataSource", ce);
        }
      }
    }
  }

  @SuppressFBWarnings("NP_LOAD_OF_KNOWN_NULL_VALUE")
  private void readTenantRow(ResultSet rs, Map<String, String> sink) {
    String code = null;
    String schema = null;
    try {
      code = rs.getString("code");
      schema = rs.getString("db_schema");
      if (code != null && schema != null && !code.isBlank() && !schema.isBlank()) {
        sink.put(code, schema);
      }
    } catch (SQLException e) {
      throw new InternalErrorException(
          TenantErrorCode.DATASOURCE_NOT_READY,
          "Invalid plt_tenant row (code=" + code + ", db_schema=" + schema + ")",
          e);
    }
  }

  @SuppressWarnings("PMD.CloseResource")
  private DataSource buildTenantDataSource(String dbSchema) {
    String searchPathSql =
        "SET search_path TO "
            + quoteIdentifier(dbSchema)
            + ", "
            + quoteIdentifier(sharedSchema)
            + ", public";

    HikariDataSource sharedHikari = unwrapSharedHikari();

    HikariConfig config = new HikariConfig();
    config.setJdbcUrl(sharedHikari.getJdbcUrl());
    config.setUsername(sharedHikari.getUsername());
    config.setPassword(sharedHikari.getPassword());
    config.setDriverClassName(sharedHikari.getDriverClassName());
    config.setPoolName("tenant-" + dbSchema);
    config.setMaximumPoolSize(sharedHikari.getMaximumPoolSize());
    config.setMinimumIdle(sharedHikari.getMinimumIdle());
    config.setConnectionTimeout(sharedHikari.getConnectionTimeout());
    config.setIdleTimeout(sharedHikari.getIdleTimeout());
    config.setMaxLifetime(sharedHikari.getMaxLifetime());
    config.setConnectionInitSql(searchPathSql);

    return new HikariDataSource(config);
  }

  private HikariDataSource unwrapSharedHikari() {
    try {
      if (sharedDataSource.isWrapperFor(HikariDataSource.class)) {
        return sharedDataSource.unwrap(HikariDataSource.class);
      }
    } catch (SQLException e) {
      throw new InternalErrorException(
          TenantErrorCode.SHARED_DS_UNWRAP_FAILED,
          "sharedDataSource.isWrapperFor(HikariDataSource.class) threw",
          e);
    }
    if (sharedDataSource instanceof HikariDataSource hikari) {
      return hikari;
    }
    throw new InternalErrorException(
        TenantErrorCode.SHARED_DS_UNWRAP_FAILED,
        "sharedDataSource must be a HikariDataSource or its proxy, actual type: "
            + sharedDataSource.getClass());
  }

  private static String quoteIdentifier(String identifier) {
    if (!TenantCodePattern.matchesSchemaIdentifier(identifier)) {
      throw new BadRequestException(
          TenantErrorCode.INVALID_SCHEMA_IDENTIFIER, new Object[] {identifier});
    }
    return "\"" + identifier + "\"";
  }

  private static ExecutorService createDaemonExecutor(String name) {
    return Executors.newSingleThreadExecutor(
        r -> {
          Thread t = new Thread(r, name);
          t.setDaemon(true);
          return t;
        });
  }
}
