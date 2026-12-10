/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.tenant.resource;

import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.framework.tenant.TenantContext;
import com.wxcount.framework.tenant.TenantNotFoundException;
import com.wxcount.framework.tenant.routing.SharedDataSourceProperties;
import com.wxcount.framework.tenant.routing.TenantDirectoryPort;
import com.wxcount.hatchet.HatchetProperties;
import com.wxcount.hatchet.HatchetTenantChannelFactory;
import com.wxcount.hatchet.TenantAccessor;
import com.wxcount.hatchet.sdk.HatchetClient;
import io.grpc.ManagedChannel;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.EmptyResultDataAccessException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("HatchetClientResolver - 未覆盖分支")
class HatchetClientResolverBranchTest {

  private static final String TENANT_A = "tenant-a";
  private static final String TENANT_A_KEY = "ht-key-for-tenant-a";

  private TenantContext tenantContext;
  private DataSource sharedDataSource;
  private HatchetClient defaultHatchetClient;
  private HatchetTenantChannelFactory channelFactory;
  private TenantAccessor tenantAccessor;
  private HatchetProperties hatchetProperties;
  private CloseableHttpClient httpClient;

  @BeforeEach
  void setUp() {
    tenantContext = mock(TenantContext.class);
    sharedDataSource = mock(DataSource.class);
    defaultHatchetClient = mock(HatchetClient.class);
    channelFactory = mock(HatchetTenantChannelFactory.class);
    tenantAccessor = mock(TenantAccessor.class);
    hatchetProperties = mock(HatchetProperties.class);
    httpClient = mock(CloseableHttpClient.class);

    ManagedChannel channel = mock(ManagedChannel.class);
    lenient().when(channel.authority()).thenReturn("mock-authority");
    lenient().when(channelFactory.getChannel(anyString(), anyString())).thenReturn(channel);
  }

  private HatchetClientResolver newResolver(
      ObjectProvider<TenantAccessor> accessorProvider,
      ObjectProvider<TenantDirectoryPort> portProvider) {
    return new HatchetClientResolver(
        tenantContext,
        sharedDataSource,
        defaultHatchetClient,
        channelFactory,
        accessorProvider,
        portProvider,
        hatchetProperties,
        httpClient,
        new SharedDataSourceProperties());
  }

  private static ObjectProvider<TenantAccessor> providerOf(TenantAccessor accessor) {
    return new ObjectProvider<>() {
      @Override
      public TenantAccessor getIfAvailable() {
        return accessor;
      }
    };
  }

  private static ObjectProvider<TenantDirectoryPort> portProviderOf(TenantDirectoryPort port) {
    return new ObjectProvider<>() {
      @Override
      public TenantDirectoryPort getIfAvailable() {
        return port;
      }
    };
  }

  private static TenantDirectoryPort routablePort(String... codes) {
    List<TenantDirectoryPort.RoutableTenant> tenants =
        Arrays.stream(codes)
            .map(code -> new TenantDirectoryPort.RoutableTenant(code, "tenant_" + code))
            .toList();
    return () -> tenants;
  }

  @Test
  @DisplayName("loadTenantKeyFromDb：active 门 miss（port 清单不含 code）→ TenantNotFoundException，不碰 DB")
  void loadTenantKeyFromDb_portGateMiss_throwsTenantNotFound() throws Exception {

    HatchetClientResolver resolver =
        newResolver(providerOf(tenantAccessor), portProviderOf(routablePort("someone-else")));
    when(tenantContext.getCurrentTenantCode()).thenReturn(TENANT_A);

    assertThatThrownBy(resolver::resolveTenantKey).isInstanceOf(TenantNotFoundException.class);

    verify(sharedDataSource, never()).getConnection();
  }

  @Test
  @DisplayName("loadTenantKeyFromDb：port 缺席 → InternalErrorException（no fallback，不跳过 active 门）")
  void loadTenantKeyFromDb_portAbsent_throwsInternalError() throws Exception {
    HatchetClientResolver resolver = newResolver(providerOf(tenantAccessor), portProviderOf(null));
    when(tenantContext.getCurrentTenantCode()).thenReturn(TENANT_A);

    assertThatThrownBy(resolver::resolveTenantKey).isInstanceOf(InternalErrorException.class);

    verify(sharedDataSource, never()).getConnection();
  }

  @Test
  @DisplayName(
      "loadTenantKeyFromDb：active 门过 + tangka_infra_location 无行（EmptyResultDataAccessException）→ TenantNotFoundException")
  void loadTenantKeyFromDb_emptyResult_throwsTenantNotFound() throws Exception {

    java.sql.Connection conn = mock(java.sql.Connection.class);
    java.sql.PreparedStatement ps = mock(java.sql.PreparedStatement.class);
    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
    when(sharedDataSource.getConnection()).thenReturn(conn);
    when(conn.prepareStatement(anyString())).thenReturn(ps);
    when(ps.executeQuery()).thenReturn(rs);
    when(rs.next()).thenReturn(false);

    HatchetClientResolver resolver =
        newResolver(providerOf(tenantAccessor), portProviderOf(routablePort(TENANT_A)));
    when(tenantContext.getCurrentTenantCode()).thenReturn(TENANT_A);

    assertThatThrownBy(resolver::resolveTenantKey).isInstanceOf(TenantNotFoundException.class);
  }

  @Test
  @DisplayName("loadTenantKeyFromDb：active 门过 + tangka_infra_location 有行 → 返回 hatchet_tenant_key")
  void loadTenantKeyFromDb_hit_returnsKey() throws Exception {
    java.sql.Connection conn = mock(java.sql.Connection.class);
    java.sql.PreparedStatement ps = mock(java.sql.PreparedStatement.class);
    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
    java.sql.ResultSetMetaData meta = mock(java.sql.ResultSetMetaData.class);
    when(sharedDataSource.getConnection()).thenReturn(conn);
    when(conn.prepareStatement(anyString())).thenReturn(ps);
    when(ps.executeQuery()).thenReturn(rs);

    when(rs.next()).thenReturn(true, false);

    when(rs.getMetaData()).thenReturn(meta);
    when(meta.getColumnCount()).thenReturn(1);
    when(rs.getString(1)).thenReturn(TENANT_A_KEY);

    HatchetClientResolver resolver =
        newResolver(providerOf(tenantAccessor), portProviderOf(routablePort(TENANT_A)));
    when(tenantContext.getCurrentTenantCode()).thenReturn(TENANT_A);

    assertThat(resolver.resolveTenantKey()).isEqualTo(TENANT_A_KEY);
  }

  @Test
  @DisplayName("resolveClientForCode：null code → TenantNotFoundException")
  void resolveClientForCode_null_throws() {
    HatchetClientResolver resolver =
        newResolver(providerOf(tenantAccessor), portProviderOf(routablePort(TENANT_A)));

    assertThatThrownBy(() -> resolver.resolveClientForCode(null))
        .isInstanceOf(TenantNotFoundException.class);
  }

  @Test
  @DisplayName("resolveClientForCode：blank code → TenantNotFoundException")
  void resolveClientForCode_blank_throws() {
    HatchetClientResolver resolver =
        newResolver(providerOf(tenantAccessor), portProviderOf(routablePort(TENANT_A)));

    assertThatThrownBy(() -> resolver.resolveClientForCode("  "))
        .isInstanceOf(TenantNotFoundException.class);
  }

  @Test
  @DisplayName("resolveClientForCode：default tenant → 直注 default client（不经 channelFactory）")
  void resolveClientForCode_default_returnsDefaultClient() {
    HatchetClientResolver resolver =
        newResolver(providerOf(tenantAccessor), portProviderOf(routablePort(TENANT_A)));

    HatchetClient client = resolver.resolveClientForCode("default");

    assertThat(client).isSameAs(defaultHatchetClient);
  }

  @Test
  @DisplayName(
      "buildPerTenantClient：无 TenantAccessor → InternalErrorException（no fallback，不回退 default client）")
  void buildPerTenantClient_noAccessor_throwsInternalError() {

    HatchetClientResolver resolver =
        newResolver(providerOf(null), portProviderOf(routablePort(TENANT_A)));

    assertThatThrownBy(() -> resolver.resolveClientForCode(TENANT_A))
        .isInstanceOf(InternalErrorException.class);
  }

  @Test
  @DisplayName("buildPerTenantClient：accessor 查无 tenant → TenantNotFoundException")
  void buildPerTenantClient_tenantNotFound_throws() {
    when(tenantAccessor.findByCode(TENANT_A)).thenReturn(Optional.empty());
    HatchetClientResolver resolver =
        newResolver(providerOf(tenantAccessor), portProviderOf(routablePort(TENANT_A)));

    assertThatThrownBy(() -> resolver.resolveClientForCode(TENANT_A))
        .isInstanceOf(TenantNotFoundException.class);
  }

  @Test
  @DisplayName("buildPerTenantClient：tenant 无 hatchet_token（blank）→ TenantNotFoundException")
  void buildPerTenantClient_blankToken_throws() {
    TenantAccessor.TenantInfo info =
        new TenantAccessor.TenantInfo(TENANT_A, TENANT_A, "active", "uuid-a", "  ");
    when(tenantAccessor.findByCode(TENANT_A)).thenReturn(Optional.of(info));
    HatchetClientResolver resolver =
        newResolver(providerOf(tenantAccessor), portProviderOf(routablePort(TENANT_A)));

    assertThatThrownBy(() -> resolver.resolveClientForCode(TENANT_A))
        .isInstanceOf(TenantNotFoundException.class);
  }

  @Test
  @DisplayName("createPerTenantClient：restApiUrl blank → gRPC-only（restTransport=null，不构造 REST）")
  void createPerTenantClient_blankRestUrl_grpcOnly() {
    TenantAccessor.TenantInfo info =
        new TenantAccessor.TenantInfo(TENANT_A, TENANT_A, "active", "uuid-a", "token-a");
    when(tenantAccessor.findByCode(TENANT_A)).thenReturn(Optional.of(info));
    when(hatchetProperties.getRestApiUrl()).thenReturn("  ");

    HatchetClientResolver resolver =
        newResolver(providerOf(tenantAccessor), portProviderOf(routablePort(TENANT_A)));

    HatchetClient client = resolver.resolveClientForCode(TENANT_A);

    assertThat(client).isNotNull();
    assertThat(client).isNotSameAs(defaultHatchetClient);
  }

  @Test
  @DisplayName("createPerTenantClient：restApiUrl + token 均有值 → 构造含 REST transport 的 client")
  void createPerTenantClient_withRestUrl_buildsRestTransport() {
    TenantAccessor.TenantInfo info =
        new TenantAccessor.TenantInfo(TENANT_A, TENANT_A, "active", "uuid-a", "token-a");
    when(tenantAccessor.findByCode(TENANT_A)).thenReturn(Optional.of(info));
    when(hatchetProperties.getRestApiUrl()).thenReturn("http://hatchet:18888");

    HatchetClientResolver resolver =
        newResolver(providerOf(tenantAccessor), portProviderOf(routablePort(TENANT_A)));

    HatchetClient client = resolver.resolveClientForCode(TENANT_A);

    assertThat(client).isNotNull();
    assertThat(client).isNotSameAs(defaultHatchetClient);
  }
}
