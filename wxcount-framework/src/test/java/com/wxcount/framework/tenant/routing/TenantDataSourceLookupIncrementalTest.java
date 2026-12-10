package com.wxcount.framework.tenant.routing;

import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.framework.event.EventBroadcaster;
import com.wxcount.framework.it.ItInfraImages;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Optional;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

@Testcontainers
class TenantDataSourceLookupIncrementalTest {

  @Container
  static final PostgreSQLContainer<?> PG =
      new PostgreSQLContainer<>(
              DockerImageName.parse(ItInfraImages.postgres()).asCompatibleSubstituteFor("postgres"))
          .withDatabaseName("tangka")
          .withUsername("tangka")
          .withPassword("tangka_dev");

  private HikariDataSource sharedDs;
  private TenantDataSourceLookup lookup;

  @BeforeEach
  void setUp() throws Exception {
    HikariConfig config = new HikariConfig();
    config.setPoolName("shared-test");
    config.setJdbcUrl(PG.getJdbcUrl());
    config.setUsername(PG.getUsername());
    config.setPassword(PG.getPassword());
    config.setMaximumPoolSize(4);
    sharedDs = new HikariDataSource(config);

    try (Connection c = sharedDs.getConnection();
        Statement s = c.createStatement()) {
      s.execute("CREATE SCHEMA IF NOT EXISTS shared");
      s.execute(
          "CREATE TABLE IF NOT EXISTS shared.plt_tenant"
              + "(code text PRIMARY KEY, db_schema text NOT NULL, status text NOT NULL)");
    }
    lookup =
        new TenantDataSourceLookup(
            sharedDs, Optional.of(mock(EventBroadcaster.class)), new SharedDataSourceProperties());
  }

  @AfterEach
  void tearDown() {
    if (lookup != null) {
      lookup.closeAll();
    }
    sharedDs.close();
  }

  @Test
  void registerTenant_new_addsToMapAndReturnsDataSource() {
    DataSource ds = lookup.registerTenant("acme", "tenant_acme");
    assertThat(ds).isNotNull();
    assertThat(lookup.getDataSource("acme")).isSameAs(ds);
    assertThat(lookup.getCodeToSchemaView()).containsEntry("acme", "tenant_acme");
  }

  @Test
  void registerTenant_unchangedSchema_doesNotRebuild() {
    DataSource ds1 = lookup.registerTenant("acme", "tenant_acme");
    DataSource ds2 = lookup.registerTenant("acme", "tenant_acme");
    assertThat(ds2).isSameAs(ds1);
    assertThat(((HikariDataSource) ds1).isClosed()).isFalse();
  }

  @Test
  void registerTenant_schemaChanged_rebuildsAndClosesOld() throws Exception {
    HikariDataSource ds1 = (HikariDataSource) lookup.registerTenant("acme", "tenant_acme");
    DataSource ds2 = lookup.registerTenant("acme", "tenant_acme_v2");
    assertThat(ds2).isNotSameAs(ds1);
    awaitClosed(ds1, 2000);
  }

  @Test
  void unregisterTenant_removesFromMapAndCloses() throws Exception {
    HikariDataSource ds = (HikariDataSource) lookup.registerTenant("acme", "tenant_acme");
    lookup.unregisterTenant("acme");
    assertThatThrownBy(() -> lookup.getDataSource("acme"))
        .isInstanceOf(InternalErrorException.class);
    awaitClosed(ds, 2000);
  }

  @Test
  void loadAll_keepsUnchanged_addsNew_removesDeleted() throws Exception {
    insertTenant("acme", "tenant_acme");
    lookup.loadAll();
    DataSource acmeDs = lookup.getDataSource("acme");

    insertTenant("beta", "tenant_beta");
    lookup.loadAll();
    assertThat(lookup.getDataSource("acme")).isSameAs(acmeDs);
    assertThat(lookup.getCodeToSchemaView()).containsOnlyKeys("acme", "beta");

    HikariDataSource acmeHikari = (HikariDataSource) acmeDs;
    deleteTenant("acme");
    lookup.loadAll();
    assertThatThrownBy(() -> lookup.getDataSource("acme"))
        .isInstanceOf(InternalErrorException.class);
    awaitClosed(acmeHikari, 2000);
  }

  private void insertTenant(String code, String schema) {
    try (Connection c = sharedDs.getConnection();
        var ps =
            c.prepareStatement(
                "INSERT INTO shared.plt_tenant(code, db_schema, status) VALUES (?,?,'active')"
                    + " ON CONFLICT (code) DO UPDATE SET db_schema = excluded.db_schema, status = excluded.status")) {
      ps.setString(1, code);
      ps.setString(2, schema);
      ps.executeUpdate();
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  private void deleteTenant(String code) {
    try (Connection c = sharedDs.getConnection();
        var ps = c.prepareStatement("DELETE FROM shared.plt_tenant WHERE code = ?")) {
      ps.setString(1, code);
      ps.executeUpdate();
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  private static void awaitClosed(HikariDataSource ds, long timeoutMs) throws InterruptedException {
    long deadline = System.currentTimeMillis() + timeoutMs;
    while (!ds.isClosed() && System.currentTimeMillis() < deadline) {
      Thread.sleep(50);
    }
    assertThat(ds.isClosed()).as("DataSource 应在 " + timeoutMs + "ms 内关闭").isTrue();
  }
}
