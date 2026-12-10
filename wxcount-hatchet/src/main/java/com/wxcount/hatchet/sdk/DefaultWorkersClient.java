/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;
import tools.jackson.core.type.TypeReference;

public final class DefaultWorkersClient implements WorkersClient {

  private static final TypeReference<WorkerListResponse> WORKER_LIST_TYPE_REF =
      new TypeReference<>() {};

  private final HatchetRestTransport transport;
  private final String tenantId;

  public DefaultWorkersClient(HatchetRestTransport transport, String tenantId) {
    this.transport = transport;
    this.tenantId = tenantId;
  }

  @Override
  public List<WorkerDto> list() {

    if (tenantId == null || tenantId.isBlank()) {
      throw new HatchetArgumentException(
          "tenantId must not be null or blank for workers list (tenant-scoped endpoint)");
    }
    WorkerListResponse response =
        transport.get(
            "/api/v1/tenants/" + HatchetRestTransport.encodeQueryParam(tenantId) + "/worker",
            WORKER_LIST_TYPE_REF);

    return response.rows().stream()
        .map(w -> new WorkerDto(w.metadata().id(), w.name(), null, null, null, w.status()))
        .collect(java.util.stream.Collectors.toList());
  }

  @Override
  public List<WorkerDto> list(String workflowId) {
    if (tenantId == null || tenantId.isBlank()) {
      throw new HatchetArgumentException(
          "tenantId must not be null or blank for workers list (tenant-scoped endpoint)");
    }
    WorkerListResponse response =
        transport.get(
            "/api/v1/tenants/"
                + HatchetRestTransport.encodeQueryParam(tenantId)
                + "/worker?workflow_id="
                + workflowId,
            WORKER_LIST_TYPE_REF);
    return response.rows().stream()
        .map(w -> new WorkerDto(w.metadata().id(), w.name(), null, null, null, w.status()))
        .collect(java.util.stream.Collectors.toList());
  }

  @Override
  public WorkerDto get(String workerId) {
    return transport.get("/api/v1/workers/" + workerId, WorkerDto.class);
  }
}
