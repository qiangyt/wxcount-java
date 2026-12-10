/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.routing;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.framework.event.EventBroadcaster;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("TenantDataSourceLookup - pure logic branches")
class TenantDataSourceLookupTest {

  private DataSource sharedDataSource;
  private SharedDataSourceProperties sharedProps;
  private TenantDataSourceLookup lookup;

  @BeforeEach
  void setUp() {
    sharedDataSource = mock(DataSource.class);
    sharedProps = new SharedDataSourceProperties();
    sharedProps.setSchema("shared");

    @SuppressWarnings("unchecked")
    ObjectProvider<TenantDirectoryPort> portProvider = mock(ObjectProvider.class);
    when(portProvider.getIfAvailable()).thenReturn(List::of);
    lookup =
        new TenantDataSourceLookup(
            sharedDataSource, portProvider, Optional.<EventBroadcaster>empty(), sharedProps);
  }

  @Test
  @DisplayName("registerTenant: invalid code (uppercase start) -> BadRequestException")
  void registerTenant_invalidCode_throws() {
    assertThatThrownBy(() -> lookup.registerTenant("Guolian", "tenant_guolian"))
        .isInstanceOf(BadRequestException.class);
  }

  @Test
  @DisplayName("registerTenant: code is null -> BadRequestException")
  void registerTenant_nullCode_throws() {
    assertThatThrownBy(() -> lookup.registerTenant(null, "tenant_guolian"))
        .isInstanceOf(BadRequestException.class);
  }

  @Test
  @DisplayName(
      "registerTenant: invalid schema (contains hyphen, SCHEMA_IDENTIFIER disallows it) -> BadRequestException")
  void registerTenant_invalidSchema_throws() {

    assertThatThrownBy(() -> lookup.registerTenant("guolian", "tenant-guolian"))
        .isInstanceOf(BadRequestException.class);
  }

  @Test
  @DisplayName(
      "getDataSource: tenant not registered -> InternalErrorException (DATASOURCE_NOT_READY)")
  void getDataSource_notRegistered_throws() {
    assertThatThrownBy(() -> lookup.getDataSource("ghost"))
        .isInstanceOf(InternalErrorException.class);
  }

  @Test
  @DisplayName(
      "getDbSchema: tenant not registered -> InternalErrorException (DATASOURCE_NOT_READY)")
  void getDbSchema_notRegistered_throws() {
    assertThatThrownBy(() -> lookup.getDbSchema("ghost"))
        .isInstanceOf(InternalErrorException.class);
  }

  @Test
  @DisplayName("isRegistered: null -> false; not registered -> false")
  void isRegistered_nullOrUnknown_false() {
    assertThat(lookup.isRegistered(null)).isFalse();
    assertThat(lookup.isRegistered("ghost")).isFalse();
  }

  @Test
  @DisplayName("getAllTargetDataSources / getCodeToSchemaView: initially empty and immutable")
  void snapshotViews_emptyAndUnmodifiable() {
    Map<String, DataSource> dsView = lookup.getAllTargetDataSources();
    Map<String, String> schemaView = lookup.getCodeToSchemaView();

    assertThat(dsView).isEmpty();
    assertThat(schemaView).isEmpty();
    assertThatThrownBy(() -> dsView.put("x", mock(DataSource.class)))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> schemaView.put("x", "y"))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  @DisplayName("closeAll: closing an empty map returns normally (executor shut down)")
  void closeAll_emptyMap_completes() {
    lookup.closeAll();

    assertThat(lookup.getAllTargetDataSources()).isEmpty();
  }

  @Test
  @DisplayName("destroy delegates to closeAll (DisposableBean cleanup)")
  void destroy_delegatesToCloseAll() {
    lookup.destroy();
    assertThat(lookup.getAllTargetDataSources()).isEmpty();
  }

  @Test
  @DisplayName(
      "registerTenant success path: sharedDataSource is not Hikari and cannot be unwrapped -> InternalErrorException (thrown before pool creation, no DB connection)")
  void registerTenant_nonHikariSharedDs_throwsUnwrapFailed() throws Exception {

    org.mockito.Mockito.when(
            sharedDataSource.isWrapperFor(com.zaxxer.hikari.HikariDataSource.class))
        .thenReturn(false);

    assertThatThrownBy(() -> lookup.registerTenant("guolian", "tenant_guolian"))
        .isInstanceOf(InternalErrorException.class);
  }
}
