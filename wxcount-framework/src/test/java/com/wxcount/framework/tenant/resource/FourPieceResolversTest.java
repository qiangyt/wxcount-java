/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.resource;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.framework.infra.minio.MinioProperties;
import com.wxcount.framework.tenant.TenantContext;
import com.wxcount.framework.tenant.TenantContextNotSetException;
import com.wxcount.framework.tenant.TenantNotFoundException;
import com.wxcount.framework.tenant.routing.SharedDataSourceProperties;
import com.wxcount.framework.tenant.routing.TenantDirectoryPort;
import com.wxcount.hatchet.HatchetProperties;
import com.wxcount.hatchet.HatchetTenantChannelFactory;
import com.wxcount.hatchet.TenantAccessor;
import com.wxcount.hatchet.sdk.HatchetClient;
import com.wxcount.hatchet.sdk.TriggerBuilder;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FourPieceResolversTest {

  private TenantContext tenantContext;

  @BeforeEach
  void setUp() {
    tenantContext = mock(TenantContext.class);
  }

  @Test
  @DisplayName("BucketResolver: current code → tenant-<code> (S3-legal naming)")
  void bucket_resolver_returns_tenant_prefixed() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("guolian");
    BucketResolver resolver = new BucketResolver(tenantContext, new MinioProperties());

    assertEquals("tenant-guolian", resolver.resolveBucketName());
  }

  @Test
  @DisplayName("BucketResolver: explicit code overload (underscores converted to hyphens)")
  void bucket_resolver_explicit_code() {
    BucketResolver resolver = new BucketResolver(tenantContext, new MinioProperties());

    assertEquals("tenant-minsheng", resolver.resolveBucketName("minsheng"));

    assertEquals("tenant-e2e-kb", resolver.resolveBucketName("e2e_kb"));
  }

  @Test
  @DisplayName("EsClientResolver: logical index → tenant_<code>_<logical>")
  void es_resolver_returns_tenant_logical_index() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("guolian");
    EsClientResolver resolver = new EsClientResolver(tenantContext);

    assertEquals("tenant_guolian_user", resolver.resolveIndexName("user"));
    assertEquals("tenant_guolian_order", resolver.resolveIndexName("order"));
  }

  @Test
  @DisplayName("EsClientResolver: invalid logical throws BadRequestException")
  void es_resolver_rejects_invalid_logical() {
    EsClientResolver resolver = new EsClientResolver(tenantContext);

    assertThrows(BadRequestException.class, () -> resolver.resolveIndexName("User"));
    assertThrows(BadRequestException.class, () -> resolver.resolveIndexName(""));
    assertThrows(BadRequestException.class, () -> resolver.resolveIndexName(null));
  }

  @Test
  @DisplayName("TenantAwareRedisTemplate: key automatically prefixed with t:<code>:")
  void redis_template_prefixed_key() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("guolian");
    StringRedisTemplate delegate = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    ValueOperations<String, String> valueOps = mock(ValueOperations.class);
    when(delegate.opsForValue()).thenReturn(valueOps);

    TenantAwareRedisTemplate tpl = new TenantAwareRedisTemplate(delegate, tenantContext);

    tpl.set("user:42", "alice");

    verify(valueOps).set("t:guolian:user:42", "alice");
    assertEquals("t:guolian:user:42", tpl.prefixed("user:42"));
  }

  @Test
  @DisplayName("TenantAwareRedisTemplate: set with TTL passes the ttl parameter through")
  void redis_template_set_with_ttl() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("minsheng");
    StringRedisTemplate delegate = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    ValueOperations<String, String> valueOps = mock(ValueOperations.class);
    when(delegate.opsForValue()).thenReturn(valueOps);

    TenantAwareRedisTemplate tpl = new TenantAwareRedisTemplate(delegate, tenantContext);

    Duration ttl = Duration.ofSeconds(60);
    tpl.set("session:1", "v", ttl);

    verify(valueOps).set("t:minsheng:session:1", "v", ttl);
  }

  @Test
  @DisplayName("TenantAwareRedisTemplate: batch delete prefixes all keys")
  void redis_template_batch_delete_prefixed() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("minsheng");
    StringRedisTemplate delegate = mock(StringRedisTemplate.class);

    TenantAwareRedisTemplate tpl = new TenantAwareRedisTemplate(delegate, tenantContext);

    tpl.delete(List.of("k1", "k2"));

    verify(delegate).delete(List.of("t:minsheng:k1", "t:minsheng:k2"));
  }

  @Test
  @DisplayName("TenantAwareRedisTemplate: multiSet prefixes all keys")
  void redis_template_multi_set_prefixed() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("minsheng");
    StringRedisTemplate delegate = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    ValueOperations<String, String> valueOps = mock(ValueOperations.class);
    when(delegate.opsForValue()).thenReturn(valueOps);

    TenantAwareRedisTemplate tpl = new TenantAwareRedisTemplate(delegate, tenantContext);

    tpl.multiSet(Map.of("a", "1", "b", "2"));

    verify(valueOps).multiSet(Map.of("t:minsheng:a", "1", "t:minsheng:b", "2"));
  }

  private static final class StubResolver extends HatchetClientResolver {
    private final String stubKey;
    private final RuntimeException stubError;
    private TenantAccessor tenantAccessorMock;

    StubResolver(
        TenantContext ctx, DataSource ds, HatchetClient client, String key, RuntimeException err) {
      super(
          ctx,
          ds,
          client,
          stubChannelFactory(),
          providerOf(mock(TenantAccessor.class)),

          portProviderOf(() -> List.of()),
          mock(com.wxcount.hatchet.HatchetProperties.class),
          mock(org.apache.hc.client5.http.impl.classic.CloseableHttpClient.class),
          new SharedDataSourceProperties());
      this.stubKey = key;
      this.stubError = err;
    }

    private static HatchetTenantChannelFactory stubChannelFactory() {
      HatchetTenantChannelFactory factory = mock(HatchetTenantChannelFactory.class);
      io.grpc.ManagedChannel channel = mock(io.grpc.ManagedChannel.class);
      org.mockito.Mockito.lenient().when(channel.authority()).thenReturn("stub-authority");
      org.mockito.Mockito.lenient()
          .when(
              factory.getChannel(
                  org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
          .thenReturn(channel);
      return factory;
    }

    @Override
    protected String loadTenantKeyFromDb(String code) {
      if (stubError != null) {
        throw stubError;
      }
      return stubKey;
    }

    void setTenantAccessorMock(TenantAccessor accessor) {
      this.tenantAccessorMock = accessor;
    }

    private HatchetClient perTenantClientMock;

    void setPerTenantClientMock(HatchetClient client) {
      this.perTenantClientMock = client;
    }

    @Override
    protected HatchetClient createPerTenantClient(
        String tenantCode,
        io.grpc.ManagedChannel channel,
        String hatchetToken,
        String hatchetTenantId) {
      return perTenantClientMock != null
          ? perTenantClientMock
          : super.createPerTenantClient(tenantCode, channel, hatchetToken, hatchetTenantId);
    }

    @Override
    protected TenantAccessor getTenantAccessor() {
      return tenantAccessorMock != null ? tenantAccessorMock : super.getTenantAccessor();
    }
  }

  @Test
  @DisplayName(
      "HatchetClientResolver: resolveTenantKey hit → returns tangka_infra_location.hatchet_tenant_key")
  void hatchet_resolver_returns_tenant_key() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("guolian");
    HatchetClientResolver resolver =
        new StubResolver(
            tenantContext,
            mock(DataSource.class),
            mock(HatchetClient.class),
            "tk-guolian-001",
            null);

    assertEquals("tk-guolian-001", resolver.resolveTenantKey());
  }

  @Test
  @DisplayName("HatchetClientResolver: context code is null → TenantContextNotSetException")
  void hatchet_resolver_no_context_throws() {
    when(tenantContext.getCurrentTenantCode()).thenReturn(null);
    HatchetClientResolver resolver =
        new StubResolver(
            tenantContext, mock(DataSource.class), mock(HatchetClient.class), "k", null);

    assertThrows(TenantContextNotSetException.class, resolver::resolveTenantKey);
  }

  @Test
  @DisplayName("HatchetClientResolver: context code is blank → TenantContextNotSetException")
  void hatchet_resolver_blank_context_throws() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("   ");
    HatchetClientResolver resolver =
        new StubResolver(
            tenantContext, mock(DataSource.class), mock(HatchetClient.class), "k", null);

    assertThrows(TenantContextNotSetException.class, resolver::resolveTenantKey);
  }

  @Test
  @DisplayName(
      "HatchetClientResolver: no routable tenant row (code not in port list / no tangka_infra_location row) -> TenantNotFoundException")
  void hatchet_resolver_unknown_tenant_throws() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("ghost");
    HatchetClientResolver resolver =
        new StubResolver(
            tenantContext,
            mock(DataSource.class),
            mock(HatchetClient.class),
            null,
            new TenantNotFoundException("not routable"));

    assertThrows(TenantNotFoundException.class, resolver::resolveTenantKey);
  }

  @Test
  @DisplayName(
      "HatchetClientResolver: triggerWorkflow delegates to HatchetClient.trigger(name).withInput(input).run()")
  void hatchet_resolver_trigger_delegates_to_hatchet_client() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("guolian");
    HatchetClient client = mock(HatchetClient.class);
    TriggerBuilder builder = mock(TriggerBuilder.class);
    when(client.trigger(eq("provision_tenant"))).thenReturn(builder);
    when(builder.withInput(eq(Map.of()))).thenReturn(builder);
    when(builder.run()).thenReturn("run-abc-001");

    TenantAccessor accessorMock = mock(TenantAccessor.class);
    TenantAccessor.TenantInfo tenantInfo =
        new TenantAccessor.TenantInfo(
            "guolian", "guolian", "active", "uuid-guolian", "token-guolian");
    when(accessorMock.findByCode(eq("guolian"))).thenReturn(java.util.Optional.of(tenantInfo));

    StubResolver resolver =
        new StubResolver(tenantContext, mock(DataSource.class), client, "tk-guolian-001", null);
    resolver.setTenantAccessorMock(accessorMock);

    resolver.setPerTenantClientMock(client);

    String runId = resolver.triggerWorkflow("provision_tenant", Map.of());

    assertEquals("run-abc-001", runId);
    verify(client).trigger("provision_tenant");
    verify(builder).withInput(Map.of());
    verify(builder).run();
  }

  @Test
  @DisplayName("HatchetClientResolver: triggerWorkflow fails fast when tenant is not registered")
  void hatchet_resolver_trigger_fails_fast_when_tenant_unknown() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("ghost");
    HatchetClient client = mock(HatchetClient.class);

    TenantAccessor accessorMock = mock(TenantAccessor.class);
    when(accessorMock.findByCode(eq("ghost"))).thenReturn(java.util.Optional.empty());

    StubResolver resolver =
        new StubResolver(
            tenantContext,
            mock(DataSource.class),
            client,
            null,
            new TenantNotFoundException("not routable"));
    resolver.setTenantAccessorMock(accessorMock);

    assertThrows(
        TenantNotFoundException.class,
        () -> resolver.triggerWorkflow("provision_tenant", Map.of()));

    verify(client, org.mockito.Mockito.never()).trigger(org.mockito.ArgumentMatchers.anyString());
  }

  @Test
  @DisplayName("HatchetClientResolver: null constructor args → IllegalArgumentException")
  void hatchet_resolver_constructor_null_args() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("guolian");
    assertThrows(
        InternalErrorException.class,
        () ->
            new HatchetClientResolver(
                null,
                mock(DataSource.class),
                mock(HatchetClient.class),
                mock(HatchetTenantChannelFactory.class),
                providerOf(mock(TenantAccessor.class)),
                portProviderOf(() -> List.of()),
                mock(HatchetProperties.class),
                mock(CloseableHttpClient.class),
                new SharedDataSourceProperties()));
    assertThrows(
        InternalErrorException.class,
        () ->
            new HatchetClientResolver(
                tenantContext,
                null,
                mock(HatchetClient.class),
                mock(HatchetTenantChannelFactory.class),
                providerOf(mock(TenantAccessor.class)),
                portProviderOf(() -> List.of()),
                mock(HatchetProperties.class),
                mock(CloseableHttpClient.class),
                new SharedDataSourceProperties()));
    assertThrows(
        InternalErrorException.class,
        () ->
            new HatchetClientResolver(
                tenantContext,
                mock(DataSource.class),
                null,
                mock(HatchetTenantChannelFactory.class),
                providerOf(mock(TenantAccessor.class)),
                portProviderOf(() -> List.of()),
                mock(HatchetProperties.class),
                mock(CloseableHttpClient.class),
                new SharedDataSourceProperties()));
    assertThrows(
        InternalErrorException.class,
        () ->
            new HatchetClientResolver(
                tenantContext,
                mock(DataSource.class),
                mock(HatchetClient.class),
                null,
                providerOf(mock(TenantAccessor.class)),
                portProviderOf(() -> List.of()),
                mock(HatchetProperties.class),
                mock(CloseableHttpClient.class),
                new SharedDataSourceProperties()));

    new HatchetClientResolver(
        tenantContext,
        mock(DataSource.class),
        mock(HatchetClient.class),
        mock(HatchetTenantChannelFactory.class),
        null,
        null,
        mock(HatchetProperties.class),
        mock(CloseableHttpClient.class),
        new SharedDataSourceProperties());

    assertThrows(
        InternalErrorException.class,
        () ->
            new HatchetClientResolver(
                tenantContext,
                mock(DataSource.class),
                mock(HatchetClient.class),
                mock(HatchetTenantChannelFactory.class),
                providerOf(mock(TenantAccessor.class)),
                portProviderOf(() -> List.of()),
                mock(HatchetProperties.class),
                mock(CloseableHttpClient.class),
                null));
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
