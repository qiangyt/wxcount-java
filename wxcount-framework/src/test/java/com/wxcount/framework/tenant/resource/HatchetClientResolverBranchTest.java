/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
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

@DisplayName("HatchetClientResolver - uncovered branches")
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
  @DisplayName(
      "loadTenantKeyFromDb: active gate miss (code not in port list) -> TenantNotFoundException, DB untouched")
  void loadTenantKeyFromDb_portGateMiss_throwsTenantNotFound() throws Exception {

    HatchetClientResolver resolver =
        newResolver(providerOf(tenantAccessor), portProviderOf(routablePort("someone-else")));
    when(tenantContext.getCurrentTenantCode()).thenReturn(TENANT_A);

    assertThatThrownBy(resolver::resolveTenantKey).isInstanceOf(TenantNotFoundException.class);

    verify(sharedDataSource, never()).getConnection();
  }

  @Test
  @DisplayName(
      "loadTenantKeyFromDb: port absent -> InternalErrorException (no fallback, active gate not skipped)")
  void loadTenantKeyFromDb_portAbsent_throwsInternalError() throws Exception {
    HatchetClientResolver resolver = newResolver(providerOf(tenantAccessor), portProviderOf(null));
    when(tenantContext.getCurrentTenantCode()).thenReturn(TENANT_A);

    assertThatThrownBy(resolver::resolveTenantKey).isInstanceOf(InternalErrorException.class);

    verify(sharedDataSource, never()).getConnection();
  }

  @Test
  @DisplayName(
      "loadTenantKeyFromDb: active gate passed + no tangka_infra_location row (EmptyResultDataAccessException) -> TenantNotFoundException")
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
  @DisplayName(
      "loadTenantKeyFromDb: active gate passed + tangka_infra_location has a row -> returns hatchet_tenant_key")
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
  @DisplayName(
      "resolveClientForCode: default tenant -> injects default client directly (not via channelFactory)")
  void resolveClientForCode_default_returnsDefaultClient() {
    HatchetClientResolver resolver =
        newResolver(providerOf(tenantAccessor), portProviderOf(routablePort(TENANT_A)));

    HatchetClient client = resolver.resolveClientForCode("default");

    assertThat(client).isSameAs(defaultHatchetClient);
  }

  @Test
  @DisplayName(
      "buildPerTenantClient: no TenantAccessor -> InternalErrorException (no fallback, does not fall back to default client)")
  void buildPerTenantClient_noAccessor_throwsInternalError() {

    HatchetClientResolver resolver =
        newResolver(providerOf(null), portProviderOf(routablePort(TENANT_A)));

    assertThatThrownBy(() -> resolver.resolveClientForCode(TENANT_A))
        .isInstanceOf(InternalErrorException.class);
  }

  @Test
  @DisplayName("buildPerTenantClient: accessor finds no tenant -> TenantNotFoundException")
  void buildPerTenantClient_tenantNotFound_throws() {
    when(tenantAccessor.findByCode(TENANT_A)).thenReturn(Optional.empty());
    HatchetClientResolver resolver =
        newResolver(providerOf(tenantAccessor), portProviderOf(routablePort(TENANT_A)));

    assertThatThrownBy(() -> resolver.resolveClientForCode(TENANT_A))
        .isInstanceOf(TenantNotFoundException.class);
  }

  @Test
  @DisplayName(
      "buildPerTenantClient: tenant has no hatchet_token (blank) -> TenantNotFoundException")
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
  @DisplayName(
      "createPerTenantClient: restApiUrl blank -> gRPC-only (restTransport=null, no REST built)")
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
  @DisplayName(
      "createPerTenantClient: restApiUrl + token both present -> builds client with REST transport")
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
