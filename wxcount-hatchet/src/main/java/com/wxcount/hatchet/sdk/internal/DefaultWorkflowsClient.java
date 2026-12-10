/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.WorkflowDto;
import com.wxcount.hatchet.sdk.WorkflowListResponse;
import com.wxcount.hatchet.sdk.WorkflowsClient;
import java.util.List;
import tools.jackson.core.type.TypeReference;

public final class DefaultWorkflowsClient implements WorkflowsClient {

  private static final TypeReference<WorkflowListResponse> WORKFLOW_LIST_TYPE_REF =
      new TypeReference<>() {};

  private final HatchetRestTransport transport;
  private final String tenantId;

  public DefaultWorkflowsClient(HatchetRestTransport transport, String tenantId) {
    this.transport = transport;
    this.tenantId = tenantId;
  }

  @Override
  public List<WorkflowDto> list() {

    HatchetRestTransport.requireTenantId(tenantId, "workflows list");
    WorkflowListResponse response =
        transport.get(
            "/api/v1/tenants/" + HatchetRestTransport.encodeQueryParam(tenantId) + "/workflows",
            WORKFLOW_LIST_TYPE_REF);

    return response.rows() == null
        ? List.of()
        : response.rows().stream().map(this::toDto).collect(java.util.stream.Collectors.toList());
  }

  @Override
  public WorkflowDto get(String workflowId) {
    return getOrDelete(workflowId, "GET");
  }

  @Override
  public boolean delete(String workflowId) {
    getOrDelete(workflowId, "DELETE");
    return true;
  }

  private WorkflowDto getOrDelete(String workflowId, String method) {
    if (workflowId == null || workflowId.isBlank()) {
      throw new HatchetArgumentException("workflowId must not be null or blank");
    }

    String path = "/api/v1/workflows/" + HatchetRestTransport.encodeQueryParam(workflowId);
    WorkflowListResponse.WorkflowRow row =
        "DELETE".equals(method)
            ? transport.delete(path, WorkflowListResponse.WorkflowRow.class)
            : transport.get(path, WorkflowListResponse.WorkflowRow.class);
    return toDto(row);
  }

  private WorkflowDto toDto(WorkflowListResponse.WorkflowRow w) {
    return new WorkflowDto(
        w.metadata().id(), w.name(), w.description(), w.isPaused(), w.tenantId());
  }
}
