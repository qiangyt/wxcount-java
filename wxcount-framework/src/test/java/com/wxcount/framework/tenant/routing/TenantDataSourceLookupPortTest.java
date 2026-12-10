/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.routing;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.framework.event.BroadcastEvent;
import com.wxcount.framework.event.BroadcastEventListener;
import com.wxcount.framework.event.EventBroadcaster;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("TenantDataSourceLookup - TenantDirectoryPort supply (proposal 2 black-boxing)")
class TenantDataSourceLookupPortTest {

  private HikariDataSource sharedDataSource;
  private SharedDataSourceProperties sharedProps;

  @BeforeEach
  void setUp() {
    sharedProps = new SharedDataSourceProperties();
    sharedProps.setSchema("ut_shared");
    HikariConfig config = new HikariConfig();
    config.setPoolName("shared-port-ut");
    config.setJdbcUrl("jdbc:fake:port-ut");
    config.setUsername("u");
    config.setPassword("p");
    config.setDriverClassName(SharedDataSourceConfigBeanTest.FakeDriver.class.getName());
    config.setMaximumPoolSize(2);
    config.setMinimumIdle(1);
    sharedDataSource = new HikariDataSource(config);
  }

  @AfterEach
  void tearDown() {
    if (sharedDataSource != null && !sharedDataSource.isClosed()) {
      sharedDataSource.close();
    }
  }

  @Test
  @DisplayName("port supplies two tenants -> getDataSource/getDbSchema routable after loadAll")
  void portSuppliesTenants_routable() {
    TenantDirectoryPort port =
        () ->
            List.of(
                new TenantDirectoryPort.RoutableTenant("acme", "tenant_acme"),
                new TenantDirectoryPort.RoutableTenant("beta", "tenant_beta"));

    TenantDataSourceLookup lookup = newLookup(providerOf(port));
    try {
      lookup.loadAll();

      assertThat(lookup.getCodeToSchemaView()).containsOnlyKeys("acme", "beta");
      assertThat(lookup.getDbSchema("acme")).isEqualTo("tenant_acme");
      assertThat(lookup.getDbSchema("beta")).isEqualTo("tenant_beta");
      assertThat(lookup.isRegistered("acme")).isTrue();
      assertThat(lookup.getDataSource("acme")).isNotNull();
      assertThat(lookup.getDataSource("beta")).isNotNull();
    } finally {
      lookup.closeAll();
    }
  }

  @Test
  @DisplayName(
      "port absent -> fail-fast at construction (routing enabled requires TenantDirectoryPort bean)")
  void portAbsent_failFastAtConstruction() {

    @SuppressWarnings("unchecked")
    ObjectProvider<TenantDirectoryPort> absent = mock(ObjectProvider.class);

    assertThatThrownBy(
            () ->
                new TenantDataSourceLookup(
                    sharedDataSource, absent, Optional.<EventBroadcaster>empty(), sharedProps))
        .isInstanceOf(InternalErrorException.class)
        .hasMessageContaining("routing enabled requires TenantDirectoryPort bean");
  }

  @Test
  @DisplayName(
      "incremental: port's second call returns one fewer tenant -> unchanged tenant pool not rebuilt, removed tenant unregistered")
  void portSecondCallFewerTenants_unregisterTakesEffect() {
    StubPort port =
        new StubPort(
            List.of(
                new TenantDirectoryPort.RoutableTenant("acme", "tenant_acme"),
                new TenantDirectoryPort.RoutableTenant("beta", "tenant_beta")));

    TenantDataSourceLookup lookup = newLookup(providerOf(port));
    try {
      lookup.loadAll();
      DataSource acmeDs = lookup.getDataSource("acme");

      port.set(List.of(new TenantDirectoryPort.RoutableTenant("acme", "tenant_acme")));
      lookup.loadAll();

      assertThat(lookup.getDataSource("acme")).isSameAs(acmeDs);
      assertThat(lookup.getCodeToSchemaView()).containsOnlyKeys("acme");
      assertThatThrownBy(() -> lookup.getDataSource("beta"))
          .isInstanceOf(InternalErrorException.class);
    } finally {
      lookup.closeAll();
    }
  }

  @Test
  @DisplayName(
      "port returns an entry with blank dbSchema -> skipped (warn), valid tenants unaffected")
  void blankDbSchemaEntry_skipped() {
    TenantDirectoryPort port =
        () ->
            List.of(
                new TenantDirectoryPort.RoutableTenant("acme", "tenant_acme"),
                new TenantDirectoryPort.RoutableTenant("bad", "   "));

    TenantDataSourceLookup lookup = newLookup(providerOf(port));
    try {
      lookup.loadAll();

      assertThat(lookup.getCodeToSchemaView()).containsOnlyKeys("acme");
      assertThat(lookup.isRegistered("bad")).isFalse();
    } finally {
      lookup.closeAll();
    }
  }

  @Test
  @DisplayName("EventBroadcaster 在岗：订阅挂上、广播事件触发 loadAll、reload 发全局广播")
  void broadcasterWiring_subscribeTriggerAndReloadPublish() {
    EventBroadcaster broadcaster = mock(EventBroadcaster.class);
    TenantDataSourceLookup lookup =
        new TenantDataSourceLookup(
            sharedDataSource,
            providerOf(
                () -> List.of(new TenantDirectoryPort.RoutableTenant("acme", "tenant_acme"))),
            Optional.of(broadcaster),
            sharedProps);
    try {
      lookup.subscribeTenantChanged();
      ArgumentCaptor<BroadcastEventListener> listener =
          ArgumentCaptor.forClass(BroadcastEventListener.class);
      verify(broadcaster).subscribeGlobal(eq("tenant.changed"), listener.capture());

      listener.getValue().onEvent(mock(BroadcastEvent.class));
      assertThat(lookup.getCodeToSchemaView()).containsOnlyKeys("acme");

      lookup.reload();
      verify(broadcaster).publishGlobal(eq("tenant.changed"), isNull());
    } finally {
      lookup.closeAll();
    }
  }

  @Test
  @DisplayName("增量：同租户 schema 变更 → 建新池替换、旧池异步关闭")
  void schemaChange_replacesPoolAndClosesOld() {
    StubPort port =
        new StubPort(List.of(new TenantDirectoryPort.RoutableTenant("acme", "tenant_acme")));
    TenantDataSourceLookup lookup = newLookup(providerOf(port));
    try {
      lookup.loadAll();
      DataSource acmeDs = lookup.getDataSource("acme");

      port.set(List.of(new TenantDirectoryPort.RoutableTenant("acme", "tenant_acme_v2")));
      lookup.loadAll();

      assertThat(lookup.getDataSource("acme")).as("schema 变更应建新池替换（非复用旧实例）").isNotSameAs(acmeDs);
      assertThat(lookup.getDbSchema("acme")).isEqualTo("tenant_acme_v2");
    } finally {
      lookup.closeAll();
    }
  }

  @Test
  @DisplayName("port 供给非法 schema 标识符（连字符）→ 建池即 BadRequestException（INVALID_SCHEMA_IDENTIFIER）")
  void invalidSchemaIdentifier_rejected() {
    TenantDataSourceLookup lookup =
        newLookup(
            providerOf(
                () -> List.of(new TenantDirectoryPort.RoutableTenant("acme", "tenant-acme"))));
    assertThatThrownBy(lookup::loadAll)
        .isInstanceOf(BadRequestException.class)
        .isInstanceOfSatisfying(
            BadRequestException.class,

            e -> assertThat(e.getArgs()).containsExactly("tenant-acme"));
  }

  @Test
  @DisplayName("closeAll 关停 closeExecutor 后再触发 asyncClose → submit 被拒退同步关闭（REE 兜底）")
  void asyncCloseAfterExecutorShutdown_fallsBackToSyncClose() {
    StubPort port =
        new StubPort(List.of(new TenantDirectoryPort.RoutableTenant("acme", "tenant_acme")));
    TenantDataSourceLookup lookup = newLookup(providerOf(port));
    lookup.loadAll();
    lookup.closeAll();

    lookup.loadAll();
    port.set(List.of(new TenantDirectoryPort.RoutableTenant("acme", "tenant_acme_v2")));
    assertThatCode(lookup::loadAll).doesNotThrowAnyException();
    assertThat(lookup.getDbSchema("acme")).isEqualTo("tenant_acme_v2");
  }

  private TenantDataSourceLookup newLookup(ObjectProvider<TenantDirectoryPort> provider) {
    return new TenantDataSourceLookup(
        sharedDataSource, provider, Optional.<EventBroadcaster>empty(), sharedProps);
  }

  @SuppressWarnings("unchecked")
  private static ObjectProvider<TenantDirectoryPort> providerOf(TenantDirectoryPort port) {
    ObjectProvider<TenantDirectoryPort> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(port);
    return provider;
  }

  private static final class StubPort implements TenantDirectoryPort {

    private List<TenantDirectoryPort.RoutableTenant> tenants;

    private StubPort(List<TenantDirectoryPort.RoutableTenant> tenants) {
      this.tenants = tenants;
    }

    private void set(List<TenantDirectoryPort.RoutableTenant> tenants) {
      this.tenants = tenants;
    }

    @Override
    public List<TenantDirectoryPort.RoutableTenant> listRoutableTenants() {
      return tenants;
    }
  }
}
