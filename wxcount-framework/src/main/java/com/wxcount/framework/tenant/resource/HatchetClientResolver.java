/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.resource;

import com.hatchet.v1.workflows.AdminServiceGrpc;
import com.hatchet.workflows.WorkflowServiceGrpc;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.framework.tenant.TenantContext;
import com.wxcount.framework.tenant.TenantContextNotSetException;
import com.wxcount.framework.tenant.TenantErrorCode;
import com.wxcount.framework.tenant.TenantNotFoundException;
import com.wxcount.framework.tenant.routing.SharedDataSourceProperties;
import com.wxcount.framework.tenant.routing.TenantDirectoryPort;
import com.wxcount.hatchet.HatchetAutoConfiguration;
import com.wxcount.hatchet.HatchetProperties;
import com.wxcount.hatchet.HatchetTenantChannelFactory;
import com.wxcount.hatchet.TenantAccessor;
import com.wxcount.hatchet.sdk.HatchetClient;
import com.wxcount.hatchet.sdk.PojoStructMapper;
import com.wxcount.hatchet.sdk.internal.HatchetRestTransport;
import io.grpc.ManagedChannel;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@ConditionalOnProperty(
    prefix = "wxcount.hatchet",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = false)
public class HatchetClientResolver {

  private final String selectTenantKeySql;

  private final TenantDirectoryPort tenantDirectoryPort;

  private static final String PLATFORM_TENANT_CODE = "default";

  private final TenantContext tenantContext;
  private final JdbcTemplate jdbcTemplate;
  private final HatchetClient defaultHatchetClient;
  private final HatchetTenantChannelFactory channelFactory;
  private final TenantAccessor tenantAccessor;
  private final HatchetProperties hatchetProperties;
  private final CloseableHttpClient httpClient;

  private final Map<String, HatchetClient> perTenantClients = new ConcurrentHashMap<>();

  public HatchetClientResolver(
      TenantContext tenantContext,
      @Qualifier("sharedDataSource") DataSource sharedDataSource,
      HatchetClient defaultHatchetClient,
      HatchetTenantChannelFactory channelFactory,
      ObjectProvider<TenantAccessor> tenantAccessorProvider,
      ObjectProvider<TenantDirectoryPort> tenantDirectoryPortProvider,
      HatchetProperties hatchetProperties,
      CloseableHttpClient httpClient,
      SharedDataSourceProperties sharedProps) {
    if (tenantContext == null) {
      throw new InternalErrorException(
          SystemErrorCode.CONFIGURATION_ERROR, "tenantContext must not be null");
    }
    if (sharedDataSource == null) {
      throw new InternalErrorException(
          SystemErrorCode.CONFIGURATION_ERROR, "sharedDataSource must not be null");
    }
    if (defaultHatchetClient == null) {
      throw new InternalErrorException(
          SystemErrorCode.CONFIGURATION_ERROR, "defaultHatchetClient must not be null");
    }
    if (channelFactory == null) {
      throw new InternalErrorException(
          SystemErrorCode.CONFIGURATION_ERROR, "channelFactory must not be null");
    }
    if (sharedProps == null) {
      throw new InternalErrorException(
          SystemErrorCode.CONFIGURATION_ERROR, "sharedProps must not be null");
    }
    this.tenantContext = tenantContext;
    this.jdbcTemplate = new JdbcTemplate(sharedDataSource);
    this.defaultHatchetClient = defaultHatchetClient;
    this.channelFactory = channelFactory;

    this.tenantAccessor =
        Optional.ofNullable(tenantAccessorProvider)
            .map(ObjectProvider::getIfAvailable)
            .orElse(null);
    this.tenantDirectoryPort =
        Optional.ofNullable(tenantDirectoryPortProvider)
            .map(ObjectProvider::getIfAvailable)
            .orElse(null);
    this.hatchetProperties = hatchetProperties;
    this.httpClient = httpClient;
    this.selectTenantKeySql =
        "SELECT hatchet_tenant_key FROM "
            + sharedProps.getSchema()
            + ".tangka_infra_location WHERE tenant_id = ?";
  }

  public String resolveTenantKey() {
    String code = currentTenantCode();
    if (code == null || code.isBlank()) {
      throw new TenantContextNotSetException(TenantErrorCode.CONTEXT_NOT_SET);
    }
    return loadTenantKeyFromDb(code);
  }

  protected String loadTenantKeyFromDb(String code) {
    requireRoutableTenant(code);
    try {
      return jdbcTemplate.queryForObject(selectTenantKeySql, String.class, code);
    } catch (EmptyResultDataAccessException e) {
      throw new TenantNotFoundException(TenantErrorCode.TENANT_NOT_FOUND, new Object[] {code}, e);
    }
  }

  private void requireRoutableTenant(String code) {
    if (tenantDirectoryPort == null) {
      throw new InternalErrorException(
          SystemErrorCode.CONFIGURATION_ERROR,
          "per-tenant hatchet tenant-key resolution requires a TenantDirectoryPort bean (which"
              + " depends on wxcount.tenant.routing.enabled=true) — not assembled in the current"
              + " context, cannot verify tenant="
              + code
              + " is routable");
    }
    boolean routable =
        tenantDirectoryPort.listRoutableTenants().stream()
            .anyMatch(tenant -> code.equals(tenant.code()));
    if (!routable) {
      throw new TenantNotFoundException(TenantErrorCode.TENANT_NOT_FOUND, new Object[] {code});
    }
  }

  public String triggerWorkflow(String workflowName, Object input) {
    HatchetClient client = resolveClient();
    return client.trigger(workflowName).withInput(input).run();
  }

  public void cancelRun(String runId) {
    HatchetClient client = resolveClient();
    client.cancel(runId);
  }

  protected HatchetClient resolveClient() {
    String code = currentTenantCode();
    if (code == null || code.isBlank()) {
      throw new TenantContextNotSetException(TenantErrorCode.CONTEXT_NOT_SET);
    }

    if (PLATFORM_TENANT_CODE.equals(code)) {
      return defaultHatchetClient;
    }

    return perTenantClients.computeIfAbsent(code, this::buildPerTenantClient);
  }

  public HatchetClient resolveClientForCode(String tenantCode) {
    if (tenantCode == null || tenantCode.isBlank()) {
      throw new TenantNotFoundException(
          TenantErrorCode.TENANT_NOT_FOUND, new Object[] {"null or blank"});
    }

    if (PLATFORM_TENANT_CODE.equals(tenantCode)) {
      return defaultHatchetClient;
    }

    return perTenantClients.computeIfAbsent(tenantCode, this::buildPerTenantClient);
  }

  private HatchetClient buildPerTenantClient(String tenantCode) {
    TenantAccessor accessor = getTenantAccessor();
    if (accessor == null) {

      throw new InternalErrorException(
          SystemErrorCode.CONFIGURATION_ERROR,
          "per-tenant hatchet routing requires a TenantAccessor bean (platform-side JpaTenantAccessor,"
              + " which depends on wxcount.tenant.routing.enabled=true) — not assembled in the current context, cannot route tenant="
              + tenantCode);
    }
    TenantAccessor.TenantInfo tenant =
        accessor
            .findByCode(tenantCode)
            .orElseThrow(
                () ->
                    new TenantNotFoundException(
                        TenantErrorCode.TENANT_NOT_FOUND, new Object[] {tenantCode}));

    String token = tenant.hatchetToken();
    if (token == null || token.isBlank()) {
      throw new TenantNotFoundException(
          TenantErrorCode.TENANT_NOT_FOUND, new Object[] {tenantCode + " (missing hatchet_token)"});
    }

    ManagedChannel channel = channelFactory.getChannel(tenantCode, token);
    return createPerTenantClient(tenantCode, channel, token, tenant.hatchetTenantId());
  }

  protected HatchetClient createPerTenantClient(
      String tenantCode, ManagedChannel channel, String hatchetToken, String hatchetTenantId) {
    if (log.isDebugEnabled()) {
      log.debug(
          "[hatchet-resolver] building per-tenant client: tenant={}, channel={}",
          tenantCode,
          channel.authority());
    }

    HatchetRestTransport restTransport = null;
    String restApiUrl = hatchetProperties.getRestApiUrl();
    if (restApiUrl != null
        && !restApiUrl.isBlank()
        && hatchetToken != null
        && !hatchetToken.isBlank()) {
      restTransport = new HatchetRestTransport(restApiUrl, hatchetToken, httpClient);
    }
    return new HatchetClient(
        WorkflowServiceGrpc.newBlockingV2Stub(channel),
        AdminServiceGrpc.newBlockingV2Stub(channel),
        new PojoStructMapper(),
        restTransport,
        hatchetTenantId);
  }

  protected TenantAccessor getTenantAccessor() {
    return tenantAccessor;
  }

  protected String currentTenantCode() {
    return tenantContext.getCurrentTenantCode();
  }
}
