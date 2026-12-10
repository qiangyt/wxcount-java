/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.resource;

import com.wxcount.framework.tenant.TenantContext;
import com.wxcount.framework.tenant.TenantContextNotSetException;
import com.wxcount.framework.tenant.routing.SharedDataSourceProperties;
import com.wxcount.framework.tenant.routing.TenantDirectoryPort;
import com.wxcount.hatchet.HatchetProperties;
import com.wxcount.hatchet.HatchetTenantChannelFactory;
import com.wxcount.hatchet.TenantAccessor;
import com.wxcount.hatchet.sdk.HatchetClient;
import com.wxcount.hatchet.sdk.TriggerBuilder;
import io.grpc.ManagedChannel;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HatchetClientResolverTest {

  private static final String TENANT_A = "tenant-a";
  private static final String TENANT_B = "tenant-b";
  private static final String HATCHET_TENANT_KEY_A = "key-for-tenant-a";
  private static final String HATCHET_TENANT_KEY_B = "key-for-tenant-b";
  private static final String TOKEN_A = "token-for-tenant-a";
  private static final String TOKEN_B = "token-for-tenant-b";

  private TenantContext tenantContext;
  private JdbcTemplate jdbcTemplate;
  private HatchetClient defaultHatchetClient;
  private HatchetTenantChannelFactory channelFactory;
  private TenantAccessor tenantAccessor;
  private ConcurrentHashMap<String, String> dbKeys;

  @BeforeEach
  void setUp() {
    tenantContext = mock(TenantContext.class);
    jdbcTemplate = mock(JdbcTemplate.class);
    defaultHatchetClient = mock(HatchetClient.class);
    channelFactory = mock(HatchetTenantChannelFactory.class);
    tenantAccessor = mock(TenantAccessor.class);
    dbKeys = new ConcurrentHashMap<>();

    TriggerBuilder mockTriggerBuilder = mock(TriggerBuilder.class);
    lenient().when(mockTriggerBuilder.withInput(any())).thenReturn(mockTriggerBuilder);
    lenient().when(mockTriggerBuilder.run()).thenReturn("mock-run-id");
    lenient().when(defaultHatchetClient.trigger(any(String.class))).thenReturn(mockTriggerBuilder);

    ManagedChannel mockChannel = mock(ManagedChannel.class);
    lenient().when(mockChannel.authority()).thenReturn("mock-authority");
    lenient().when(channelFactory.getChannel(any(), any())).thenReturn(mockChannel);
  }

  @Nested
  @DisplayName("scenario 1: two tenants trigger via their own channels")
  class TwoTenantsTriggerDifferentChannels {

    @Test
    @DisplayName("triggerWorkflow of different tenants calls different HatchetClients")
    void differentTenants_shouldUseDifferentClients() throws Exception {

      when(tenantContext.getCurrentTenantCode()).thenReturn(TENANT_A);
      dbKeys.put(TENANT_A, HATCHET_TENANT_KEY_A);
      setupTenantAccessor(TENANT_A, TOKEN_A);

      HatchetClientResolver resolver = createResolver();
      String runIdA = resolver.triggerWorkflow("sample-workflow", "{}");

      when(tenantContext.getCurrentTenantCode()).thenReturn(TENANT_B);
      dbKeys.put(TENANT_B, HATCHET_TENANT_KEY_B);
      setupTenantAccessor(TENANT_B, TOKEN_B);

      HatchetClientResolver resolverB = createResolver();
      String runIdB = resolverB.triggerWorkflow("sample-workflow", "{}");

      assertThat(runIdA).isEqualTo("mock-run-id");
      assertThat(runIdB).isEqualTo("mock-run-id");
      verify(channelFactory).getChannel(eq(TENANT_A), eq(TOKEN_A));
      verify(channelFactory).getChannel(eq(TENANT_B), eq(TOKEN_B));
    }

    @Test
    @DisplayName("multiple triggers of the same tenant reuse the same client (cache effective)")
    void sameTenantMultipleTriggers_shouldReuseClient() throws Exception {

      when(tenantContext.getCurrentTenantCode()).thenReturn(TENANT_A);
      dbKeys.put(TENANT_A, HATCHET_TENANT_KEY_A);
      setupTenantAccessor(TENANT_A, TOKEN_A);

      HatchetClientResolver resolver = createResolver();

      String firstRunId = resolver.triggerWorkflow("sample-workflow", "{}");
      String secondRunId = resolver.triggerWorkflow("sample-workflow", "{}");

      assertThat(firstRunId).isEqualTo("mock-run-id");
      assertThat(secondRunId).isEqualTo("mock-run-id");
      verify(channelFactory).getChannel(eq(TENANT_A), eq(TOKEN_A));
      verify(tenantAccessor, times(1)).findByCode(TENANT_A);
    }

    @Test
    @DisplayName("triggerWorkflow internally resolves the tenant key and routes correctly")
    void triggerWorkflow_shouldResolveTenantKeyAndRoute() throws Exception {

      when(tenantContext.getCurrentTenantCode()).thenReturn(TENANT_A);
      dbKeys.put(TENANT_A, HATCHET_TENANT_KEY_A);
      setupTenantAccessor(TENANT_A, TOKEN_A);

      HatchetClientResolver resolver = createResolver();

      String runId = resolver.triggerWorkflow("sample-workflow", "{}");

      InOrder inOrder = inOrder(tenantContext, perTenantClient);
      inOrder.verify(tenantContext).getCurrentTenantCode();
      inOrder.verify(perTenantClient).trigger(eq("sample-workflow"));
      verify(defaultHatchetClient, never()).trigger(any(String.class));

      assertThat(runId).isEqualTo("mock-run-id");
    }
  }

  @Nested
  @DisplayName("scenario 2: fail-fast preserved when context is not set")
  class ContextNotSetFailFastPreserved {

    @Test
    @DisplayName("throws TenantContextNotSetException when there is no tenant context")
    void noTenantContext_shouldThrowTenantContextNotSetException() {

      when(tenantContext.getCurrentTenantCode()).thenReturn(null);

      HatchetClientResolver resolver = createResolver();
      assertThatThrownBy(() -> resolver.triggerWorkflow("sample-workflow", "{}"))
          .isInstanceOf(TenantContextNotSetException.class);
    }

    @Test
    @DisplayName("throws TenantContextNotSetException when tenant code is an empty string")
    void blankTenantCode_shouldThrowTenantContextNotSetException() {

      when(tenantContext.getCurrentTenantCode()).thenReturn("  ");

      HatchetClientResolver resolver = createResolver();
      assertThatThrownBy(() -> resolver.triggerWorkflow("sample-workflow", "{}"))
          .isInstanceOf(TenantContextNotSetException.class);
    }

    @Test
    @DisplayName("resolveTenantKey also throws when there is no context")
    void resolveTenantKey_noContext_shouldThrow() {

      when(tenantContext.getCurrentTenantCode()).thenReturn(null);

      HatchetClientResolver resolver = createResolver();
      assertThatThrownBy(resolver::resolveTenantKey)
          .isInstanceOf(TenantContextNotSetException.class);
    }
  }

  @Nested
  @DisplayName("scenario 3: platform direct-injection path is unaffected")
  class PlatformDirectInjectionPathUnchanged {

    @Test
    @DisplayName("default tenant trigger still uses the injected HatchetClient bean")
    void defaultTenant_shouldUseInjectedBean() throws Exception {

      when(tenantContext.getCurrentTenantCode()).thenReturn("default");
      dbKeys.put("default", "default-tenant-key");

      HatchetClientResolver resolver = createResolver();

      String runId = resolver.triggerWorkflow("provision-tenant", "{}");

      assertThat(runId).isEqualTo("mock-run-id");
      verify(defaultHatchetClient).trigger(eq("provision-tenant"));
    }

    @Test
    @DisplayName("cancelRun also supports routing")
    void cancelRun_shouldRouteCorrectly() throws Exception {

      when(tenantContext.getCurrentTenantCode()).thenReturn(TENANT_A);
      dbKeys.put(TENANT_A, HATCHET_TENANT_KEY_A);
      setupTenantAccessor(TENANT_A, TOKEN_A);

      HatchetClientResolver resolver = createResolver();

      resolver.cancelRun("run-id-123");

      verify(perTenantClient).cancel(eq("run-id-123"));
      verify(defaultHatchetClient, never()).cancel(any(String.class));
    }
  }

  private void setupTenantAccessor(String tenantCode, String token) {
    TenantAccessor.TenantInfo tenantInfo =
        new TenantAccessor.TenantInfo(
            tenantCode, tenantCode, "active", "uuid-" + tenantCode, token);
    when(tenantAccessor.findByCode(eq(tenantCode))).thenReturn(Optional.of(tenantInfo));
  }

  private HatchetClient perTenantClient;

  private HatchetClientResolver createResolver() {
    DataSource sharedDataSource = mock(DataSource.class);
    TriggerBuilder perTenantTriggerBuilder = mock(TriggerBuilder.class);
    lenient().when(perTenantTriggerBuilder.withInput(any())).thenReturn(perTenantTriggerBuilder);
    lenient().when(perTenantTriggerBuilder.run()).thenReturn("mock-run-id");
    perTenantClient = mock(HatchetClient.class);
    lenient().when(perTenantClient.trigger(any(String.class))).thenReturn(perTenantTriggerBuilder);
    HatchetProperties hatchetProperties = mock(HatchetProperties.class);
    CloseableHttpClient httpClient = mock(CloseableHttpClient.class);
    return new HatchetClientResolver(
        tenantContext,
        sharedDataSource,
        defaultHatchetClient,
        channelFactory,
        providerOf(tenantAccessor),
        portProviderOf(() -> List.of()),
        hatchetProperties,
        httpClient,
        new SharedDataSourceProperties()) {
      @Override
      protected String loadTenantKeyFromDb(String code) {
        return dbKeys.getOrDefault(code, "unknown-key");
      }

      @Override
      protected HatchetClient createPerTenantClient(
          String tenantCode, ManagedChannel channel, String hatchetToken, String hatchetTenantId) {
        return perTenantClient;
      }
    };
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
}
