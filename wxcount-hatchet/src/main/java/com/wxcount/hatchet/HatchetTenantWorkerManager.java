/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.v1.workflows.AdminServiceGrpc;
import com.hatchet.workflows.WorkflowServiceGrpc;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.hatchet.sdk.HatchetClient;
import com.wxcount.hatchet.sdk.PojoStructMapper;
import com.wxcount.hatchet.sdk.Workflow;
import io.grpc.ManagedChannel;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationContext;

@Slf4j
public class HatchetTenantWorkerManager {

  private static final String WORKER_NAME_PREFIX = "worker-";

  private final TenantAccessor tenantAccessor;
  private final HatchetTenantChannelFactory channelFactory;
  private final HatchetManagementClient managementClient;
  private final ApplicationContext applicationContext;
  private final HatchetClient hatchetClient;
  private final Duration heartbeatInterval;
  private final BiConsumer<String, HatchetWorkerBootstrap> onCreate;

  private final Map<String, HatchetWorkerBootstrap> bootstraps = new ConcurrentHashMap<>();

  public HatchetTenantWorkerManager(
      TenantAccessor tenantAccessor,
      HatchetTenantChannelFactory channelFactory,
      HatchetManagementClient managementClient,
      ApplicationContext applicationContext,
      HatchetClient hatchetClient,
      Duration heartbeatInterval) {
    this(
        tenantAccessor,
        channelFactory,
        managementClient,
        applicationContext,
        hatchetClient,
        heartbeatInterval,
        (code, bootstrap) -> {});
  }

  public HatchetTenantWorkerManager(
      TenantAccessor tenantAccessor,
      HatchetTenantChannelFactory channelFactory,
      HatchetManagementClient managementClient,
      ApplicationContext applicationContext,
      HatchetClient hatchetClient,
      Duration heartbeatInterval,
      BiConsumer<String, HatchetWorkerBootstrap> onCreate) {
    this.tenantAccessor = tenantAccessor;
    this.channelFactory = channelFactory;
    this.managementClient = managementClient;
    this.applicationContext = applicationContext;
    this.hatchetClient = hatchetClient;
    this.heartbeatInterval = heartbeatInterval;
    this.onCreate = onCreate;
  }

  public void start() {
    List<TenantAccessor.TenantInfo> tenants = tenantAccessor.findActiveTenants();
    log.info("[hatchet-worker] starting traversal: active tenants count={}", tenants.size());

    for (TenantAccessor.TenantInfo tenant : tenants) {
      try {
        attachInternal(tenant);
      } catch (Exception e) {

        log.warn("[hatchet-worker] failed to attach tenant={}, continuing...", tenant.code(), e);
      }
    }
  }

  public void attach(String tenantCode, String hatchetTenantId, String hatchetToken) {

    String slug = "tenant_" + tenantCode;
    TenantAccessor.TenantInfo tenant =
        new TenantAccessor.TenantInfo(tenantCode, slug, "active", hatchetTenantId, hatchetToken);
    attachInternal(tenant);
  }

  private void attachInternal(TenantAccessor.TenantInfo initialTenant) {

    if (bootstraps.containsKey(initialTenant.code())) {
      if (log.isDebugEnabled()) {
        log.debug("[hatchet-worker] tenant already attached: {}", initialTenant.code());
      }
      return;
    }

    String effectiveToken = initialTenant.hatchetToken();
    TenantAccessor.TenantInfo currentTenant = initialTenant;

    if (initialTenant.hatchetTenantId() == null || initialTenant.hatchetTenantId().isBlank()) {

      boolean healed = selfHeal(currentTenant);
      if (!healed) {
        log.warn("[hatchet-worker] self-heal failed for tenant={}, skipping", currentTenant.code());
        return;
      }

      final String lookupCode = currentTenant.code();
      TenantAccessor.TenantInfo updatedTenant =
          tenantAccessor
              .findByCode(lookupCode)
              .orElseThrow(
                  () ->
                      new InternalErrorException(
                          SystemErrorCode.ILLEGAL_STATE,
                          "tenant not found after self-heal: " + lookupCode));
      effectiveToken = updatedTenant.hatchetToken();
      currentTenant = updatedTenant;
    } else if (effectiveToken == null || effectiveToken.isBlank()) {

      boolean healed = selfHealMissingToken(currentTenant, initialTenant.hatchetTenantId());
      if (!healed) {
        log.warn(
            "[hatchet-worker] token mint failed for tenant={}, skipping", currentTenant.code());
        return;
      }
      final String lookupCode2 = currentTenant.code();
      TenantAccessor.TenantInfo updatedTenant =
          tenantAccessor
              .findByCode(lookupCode2)
              .orElseThrow(
                  () ->
                      new InternalErrorException(
                          SystemErrorCode.ILLEGAL_STATE,
                          "tenant not found after mint: " + lookupCode2));
      effectiveToken = updatedTenant.hatchetToken();
      currentTenant = updatedTenant;
    }

    ManagedChannel channel = channelFactory.getChannel(currentTenant.code(), effectiveToken);

    HatchetWorkerBootstrap bootstrap = new HatchetWorkerBootstrap(channel);

    Map<String, Object> workflowBeans = applicationContext.getBeansWithAnnotation(Workflow.class);
    if (workflowBeans.isEmpty()) {
      log.warn("[hatchet-worker] no @Workflow bean found for tenant={}", currentTenant.code());
    } else {
      List<Object> beans = List.copyOf(workflowBeans.values());
      bootstrap.registerWorkflows(beans);

      HatchetClient perTenantClient =
          new HatchetClient(
              WorkflowServiceGrpc.newBlockingV2Stub(channel),
              AdminServiceGrpc.newBlockingV2Stub(channel),
              new PojoStructMapper());
      for (Object bean : beans) {
        perTenantClient.registerWorkflow(bean.getClass());
      }
      log.info(
          "[hatchet-worker] registered {} workflow beans for tenant={}",
          beans.size(),
          currentTenant.code());
    }

    String workerName = workerName(currentTenant.code());
    bootstrap.register(workerName, List.of(), List.of());

    bootstrap.startHeartbeat(heartbeatInterval);

    bootstrap.listenWithDispatcher();

    bootstraps.put(currentTenant.code(), bootstrap);
    onCreate.accept(currentTenant.code(), bootstrap);

    log.info(
        "[hatchet-worker] attached and started tenant={}, workerName={}",
        currentTenant.code(),
        workerName);
  }

  private boolean selfHeal(TenantAccessor.TenantInfo tenant) {
    try {

      String newTenantId = managementClient.createTenantOrGetExisting(tenant.name(), tenant.code());
      log.info(
          "[hatchet-worker] self-heal created tenant: tenantId={}, slug={}",
          newTenantId,
          tenant.code());

      String workerName = workerName(tenant.code());
      String newToken = managementClient.mintToken(newTenantId, workerName);
      log.info("[hatchet-worker] self-heal minted token for tenant={}", tenant.code());

      tenantAccessor.updateHatchetCredentials(tenant.code(), newTenantId, newToken);
      return true;
    } catch (Exception e) {
      log.error("[hatchet-worker] self-heal failed for tenant={}", tenant.code(), e);
      return false;
    }
  }

  private boolean selfHealMissingToken(TenantAccessor.TenantInfo tenant, String existingTenantId) {
    try {
      String workerName = workerName(tenant.code());
      String newToken = managementClient.mintToken(existingTenantId, workerName);
      tenantAccessor.updateHatchetCredentials(tenant.code(), existingTenantId, newToken);
      return true;
    } catch (Exception e) {
      log.error("[hatchet-worker] token mint failed for tenant={}", tenant.code(), e);
      return false;
    }
  }

  private String workerName(String tenantCode) {
    return WORKER_NAME_PREFIX + tenantCode;
  }

  public void detach(String tenantCode) {
    HatchetWorkerBootstrap bootstrap = bootstraps.remove(tenantCode);
    if (bootstrap != null) {
      bootstrap.close();
      channelFactory.evict(tenantCode);
      log.info("[hatchet-worker] detached tenant={}", tenantCode);
    }
  }

  public void close() {
    if (bootstraps.isEmpty()) {
      return;
    }
    log.info("[hatchet-worker] closing all bootstraps, count={}", bootstraps.size());
    bootstraps.forEach(
        (code, bootstrap) -> {
          bootstrap.close();
          channelFactory.evict(code);
        });
    bootstraps.clear();
  }

  HatchetWorkerBootstrap getBootstrapForTesting(String tenantCode) {
    return bootstraps.get(tenantCode);
  }
}
