/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.routing;

import com.wxcount.framework.tenant.TenantContext;
import com.zaxxer.hikari.HikariDataSource;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Driver;
import java.sql.DriverPropertyInfo;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("SharedDataSourceConfig - bean method behavior")
class SharedDataSourceConfigBeanTest {

  @Test
  @DisplayName(
      "tenantRoutingDataSource: loadAll first, then assemble; getConnection routes to tenant pool by TenantContext")
  void tenantRoutingDataSource_loadsThenRoutes() throws Exception {
    TenantDataSourceLookup lookup = mock(TenantDataSourceLookup.class);
    TenantContext tenantContext = mock(TenantContext.class);
    DataSource tenantDs = mock(DataSource.class);
    Connection tenantConn = mock(Connection.class);
    when(lookup.getAllTargetDataSources()).thenReturn(Map.of("t_alpha", tenantDs));
    when(lookup.getDataSource("t_alpha")).thenReturn(tenantDs);
    when(tenantDs.getConnection()).thenReturn(tenantConn);
    when(tenantContext.getCurrentTenantCode()).thenReturn("t_alpha");

    DataSource ds = new SharedDataSourceConfig().tenantRoutingDataSource(lookup, tenantContext);

    verify(lookup).loadAll();
    assertThat(ds).isInstanceOf(TenantRoutingDataSource.class);

    assertThat(ds.getConnection()).isSameAs(tenantConn);
  }

  @Test
  @DisplayName(
      "sharedDataSource(skipMigration=true): Hikari pool assembled, connection init runs SET search_path, Flyway skipped")
  void sharedDataSource_skipMigration_buildsPoolWithSearchPath() throws Exception {
    SharedDataSourceProperties props = new SharedDataSourceProperties();
    props.setUrl("jdbc:fake:shared");
    props.setUsername("u");
    props.setPassword("p");
    props.setDriverClassName(FakeDriver.class.getName());
    props.setSchema("ut_shared_schema");
    props.setSkipMigration(true);
    props.setMaximumPoolSize(1);
    props.setMinimumIdle(1);

    FakeDriver.executedSql.clear();
    try (HikariDataSource ds =
        (HikariDataSource) new SharedDataSourceConfig().sharedDataSource(props)) {

      assertThat(ds.getPoolName()).isEqualTo("shared-shared");

      try (Connection conn = ds.getConnection()) {
        assertThat(conn).isNotNull();
        assertThat(conn.isValid(1)).isTrue();
      }
    }

    assertThat(FakeDriver.executedSql).contains("SET search_path TO ut_shared_schema, public");
  }

  public static final class FakeDriver implements Driver {

    static final List<String> executedSql = new CopyOnWriteArrayList<>();

    public FakeDriver() {}

    @Override
    public Connection connect(String url, Properties info) {
      return acceptsURL(url) ? newFakeConnection() : null;
    }

    @Override
    public boolean acceptsURL(String url) {
      return url != null && url.startsWith("jdbc:fake:");
    }

    @Override
    public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) {
      return new DriverPropertyInfo[0];
    }

    @Override
    public int getMajorVersion() {
      return 1;
    }

    @Override
    public int getMinorVersion() {
      return 0;
    }

    @Override
    public boolean jdbcCompliant() {
      return false;
    }

    @Override
    public Logger getParentLogger() {
      return Logger.getGlobal();
    }

    private static Connection newFakeConnection() {
      return (Connection)
          Proxy.newProxyInstance(
              FakeDriver.class.getClassLoader(),
              new Class<?>[] {Connection.class},
              (proxy, method, args) ->
                  switch (method.getName()) {
                    case "createStatement" -> newFakeStatement();
                    case "getMetaData" -> newFakeMetaData();
                    case "isClosed" -> false;
                    case "isValid" -> true;
                    case "getAutoCommit" -> true;
                    case "isReadOnly" -> false;
                    case "getTransactionIsolation" -> Connection.TRANSACTION_READ_COMMITTED;
                    case "toString" -> "FakeConnection";
                    default -> defaultReturnValue(method.getReturnType());
                  });
    }

    private static Statement newFakeStatement() {
      return (Statement)
          Proxy.newProxyInstance(
              FakeDriver.class.getClassLoader(),
              new Class<?>[] {Statement.class},
              (proxy, method, args) -> {
                if ("execute".equals(method.getName())
                    && args != null
                    && args.length == 1
                    && args[0] instanceof String sql) {
                  executedSql.add(sql);
                  return false;
                }
                if ("toString".equals(method.getName())) {
                  return "FakeStatement";
                }
                return defaultReturnValue(method.getReturnType());
              });
    }

    private static DatabaseMetaData newFakeMetaData() {
      return (DatabaseMetaData)
          Proxy.newProxyInstance(
              FakeDriver.class.getClassLoader(),
              new Class<?>[] {DatabaseMetaData.class},
              (proxy, method, args) ->
                  switch (method.getName()) {
                    case "getDatabaseProductName" -> "FakePG";
                    case "getDriverName" -> "FakeDriver";
                    case "getDriverVersion" -> "1.0";
                    case "toString" -> "FakeMetaData";
                    default -> defaultReturnValue(method.getReturnType());
                  });
    }

    private static Object defaultReturnValue(Class<?> returnType) {
      if (returnType == void.class || !returnType.isPrimitive()) {
        return null;
      }
      if (returnType == boolean.class) {
        return false;
      }
      if (returnType == char.class) {
        return '\0';
      }
      if (returnType == long.class) {
        return 0L;
      }
      if (returnType == float.class) {
        return 0f;
      }
      if (returnType == double.class) {
        return 0d;
      }
      return 0;
    }
  }
}
