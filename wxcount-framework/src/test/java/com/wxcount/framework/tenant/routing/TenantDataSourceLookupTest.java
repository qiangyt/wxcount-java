/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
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

@DisplayName("TenantDataSourceLookup - 纯逻辑分支")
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
  @DisplayName("registerTenant：code 非法（大写开头）→ BadRequestException")
  void registerTenant_invalidCode_throws() {
    assertThatThrownBy(() -> lookup.registerTenant("Guolian", "tenant_guolian"))
        .isInstanceOf(BadRequestException.class);
  }

  @Test
  @DisplayName("registerTenant：code 为 null → BadRequestException")
  void registerTenant_nullCode_throws() {
    assertThatThrownBy(() -> lookup.registerTenant(null, "tenant_guolian"))
        .isInstanceOf(BadRequestException.class);
  }

  @Test
  @DisplayName("registerTenant：schema 非法（含连字符，SCHEMA_IDENTIFIER 不允许）→ BadRequestException")
  void registerTenant_invalidSchema_throws() {

    assertThatThrownBy(() -> lookup.registerTenant("guolian", "tenant-guolian"))
        .isInstanceOf(BadRequestException.class);
  }

  @Test
  @DisplayName("getDataSource：tenant 未注册 → InternalErrorException（DATASOURCE_NOT_READY）")
  void getDataSource_notRegistered_throws() {
    assertThatThrownBy(() -> lookup.getDataSource("ghost"))
        .isInstanceOf(InternalErrorException.class);
  }

  @Test
  @DisplayName("getDbSchema：tenant 未注册 → InternalErrorException（DATASOURCE_NOT_READY）")
  void getDbSchema_notRegistered_throws() {
    assertThatThrownBy(() -> lookup.getDbSchema("ghost"))
        .isInstanceOf(InternalErrorException.class);
  }

  @Test
  @DisplayName("isRegistered：null → false；未注册 → false")
  void isRegistered_nullOrUnknown_false() {
    assertThat(lookup.isRegistered(null)).isFalse();
    assertThat(lookup.isRegistered("ghost")).isFalse();
  }

  @Test
  @DisplayName("getAllTargetDataSources / getCodeToSchemaView：初始为空且不可变")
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
  @DisplayName("closeAll：空 map 关闭正常返回（executor 关停）")
  void closeAll_emptyMap_completes() {
    lookup.closeAll();

    assertThat(lookup.getAllTargetDataSources()).isEmpty();
  }

  @Test
  @DisplayName("destroy 委托 closeAll（DisposableBean 清理）")
  void destroy_delegatesToCloseAll() {
    lookup.destroy();
    assertThat(lookup.getAllTargetDataSources()).isEmpty();
  }

  @Test
  @DisplayName(
      "registerTenant 成功路径：sharedDataSource 非 Hikari 且不可 unwrap → InternalErrorException（建池前抛出，不连 DB）")
  void registerTenant_nonHikariSharedDs_throwsUnwrapFailed() throws Exception {

    org.mockito.Mockito.when(
            sharedDataSource.isWrapperFor(com.zaxxer.hikari.HikariDataSource.class))
        .thenReturn(false);

    assertThatThrownBy(() -> lookup.registerTenant("guolian", "tenant_guolian"))
        .isInstanceOf(InternalErrorException.class);
  }
}
