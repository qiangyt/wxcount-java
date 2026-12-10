package com.wxcount.framework.tenant.routing;

import com.wxcount.framework.event.BroadcastEvent;
import com.wxcount.framework.event.BroadcastEventListener;
import com.wxcount.framework.event.EventBroadcaster;
import com.wxcount.framework.it.ItInfraImages;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@Testcontainers
class TenantDataSourceLookupBroadcastTest {

  @Container
  static final PostgreSQLContainer<?> PG =
      new PostgreSQLContainer<>(
              DockerImageName.parse(ItInfraImages.postgres()).asCompatibleSubstituteFor("postgres"))
          .withDatabaseName("tangka")
          .withUsername("tangka")
          .withPassword("tangka_dev");

  private HikariDataSource sharedDs;
  private EventBroadcaster mockBroadcaster;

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
    mockBroadcaster = mock(EventBroadcaster.class);
  }

  @AfterEach
  void tearDown() {
    if (sharedDs != null && !sharedDs.isClosed()) {
      sharedDs.close();
    }
  }

  @Test
  @DisplayName("@PostConstruct：EventBroadcaster 存在时，订阅 tenant.changed")
  void postConstruct_subscribesWhenBroadcasterPresent() {

    TenantDataSourceLookup lookup =
        new TenantDataSourceLookup(
            sharedDs, Optional.of(mockBroadcaster), new SharedDataSourceProperties());

    lookup.subscribeTenantChanged();

    verify(mockBroadcaster)
        .subscribeGlobal(eq("tenant.changed"), any(BroadcastEventListener.class));
  }

  @Test
  @DisplayName("listener 收到广播：回调 loadAll()")
  void listenerCallback_triggersLoadAll() throws Exception {

    insertTenant("acme", "tenant_acme");
    TenantDataSourceLookup lookup =
        new TenantDataSourceLookup(
            sharedDs, Optional.of(mockBroadcaster), new SharedDataSourceProperties());

    lookup.subscribeTenantChanged();

    BroadcastEventListener[] capturedListener = new BroadcastEventListener[1];
    org.mockito.ArgumentCaptor<BroadcastEventListener> listenerCaptor =
        org.mockito.ArgumentCaptor.forClass(BroadcastEventListener.class);
    verify(mockBroadcaster).subscribeGlobal(eq("tenant.changed"), listenerCaptor.capture());
    capturedListener[0] = listenerCaptor.getValue();

    lookup.loadAll();

    BroadcastEvent event =
        new BroadcastEvent(
            "tenant.changed", null, null, "other-instance", System.currentTimeMillis());
    capturedListener[0].onEvent(event);

    assertThat(lookup.getCodeToSchemaView()).containsKey("acme");
  }

  @Test
  @DisplayName("reload()：先 loadAll 再 publishGlobal")
  void reload_loadAllThenPublishGlobal() throws Exception {

    insertTenant("acme", "tenant_acme");
    TenantDataSourceLookup lookup =
        new TenantDataSourceLookup(
            sharedDs, Optional.of(mockBroadcaster), new SharedDataSourceProperties());

    lookup.loadAll();

    lookup.reload();

    verify(mockBroadcaster, times(1)).publishGlobal(eq("tenant.changed"), eq(null));
    assertThat(lookup.getCodeToSchemaView()).containsKey("acme");
  }

  @Test
  @DisplayName("EventBroadcaster 缺失时：不订阅，reload 仅 loadAll")
  void eventBroadcasterMissing_noSubscription_reloadOnlyLoadAll() throws Exception {

    insertTenant("acme", "tenant_acme");
    TenantDataSourceLookup lookup =
        new TenantDataSourceLookup(sharedDs, Optional.empty(), new SharedDataSourceProperties());

    lookup.subscribeTenantChanged();

    lookup.reload();

    assertThat(lookup.getCodeToSchemaView()).containsKey("acme");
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
}
