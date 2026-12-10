/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.WorkerDto;
import com.wxcount.hatchet.sdk.WorkerListResponse;
import com.wxcount.hatchet.sdk.WorkersClient;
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

    HatchetRestTransport.requireTenantId(tenantId, "workers list");
    WorkerListResponse response =
        transport.get(
            "/api/v1/tenants/" + HatchetRestTransport.encodeQueryParam(tenantId) + "/worker",
            WORKER_LIST_TYPE_REF);

    return response.rows() == null
        ? List.of()
        : response.rows().stream().map(this::toDto).collect(java.util.stream.Collectors.toList());
  }

  @Override
  public WorkerDto get(String workerId) {
    if (workerId == null || workerId.isBlank()) {
      throw new HatchetArgumentException("workerId must not be null or blank");
    }

    WorkerListResponse.WorkerSummary worker =
        transport.get(
            "/api/v1/workers/" + HatchetRestTransport.encodeQueryParam(workerId),
            WorkerListResponse.WorkerSummary.class);
    return toDto(worker);
  }

  private WorkerDto toDto(WorkerListResponse.WorkerSummary w) {
    return new WorkerDto(w.metadata().id(), w.name(), w.type(), w.lastHeartbeatAt(), w.status());
  }
}
