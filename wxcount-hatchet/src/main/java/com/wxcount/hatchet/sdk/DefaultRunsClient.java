/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.type.TypeReference;

@Slf4j
public final class DefaultRunsClient implements RunsClient {

  private static final TypeReference<List<RunDto>> LIST_TYPE_REF = new TypeReference<>() {};
  private static final TypeReference<WorkflowRunListResponse> WORKFLOW_RUN_LIST_TYPE_REF =
      new TypeReference<>() {};

  private final HatchetRestTransport transport;

  private final String tenantId;

  public DefaultRunsClient(HatchetRestTransport transport) {
    this(transport, null);
  }

  public DefaultRunsClient(HatchetRestTransport transport, String tenantId) {
    this.transport = transport;
    this.tenantId = tenantId;
  }

  @Override
  public RunDto get(String runId) {
    return transport.get(
        "/api/v1/runs/" + HatchetRestTransport.encodeQueryParam(runId), RunDto.class);
  }

  @Override
  public HatchetRunStatus getStatus(String runId) {
    RunDto run = get(runId);
    return run.status();
  }

  @Override
  public RestoreTaskResult restore(String taskExternalId) {
    if (taskExternalId == null || taskExternalId.isBlank()) {
      throw new HatchetArgumentException("taskExternalId must not be null or blank");
    }
    String path =
        "/api/v1/stable/tasks/"
            + HatchetRestTransport.encodeQueryParam(taskExternalId)
            + "/restore";

    return transport.post(path, null, RestoreTaskResult.class);
  }

  @Override
  public BranchResult branchDurableTask(String taskExternalId, long nodeId, long branchId) {
    if (taskExternalId == null || taskExternalId.isBlank()) {
      throw new HatchetArgumentException("taskExternalId must not be null or blank");
    }

    if (tenantId == null || tenantId.isBlank()) {
      throw new HatchetArgumentException(
          "tenantId must not be null or blank for branchDurableTask (tenant-scoped endpoint)");
    }
    String path =
        "/api/v1/stable/tenants/"
            + HatchetRestTransport.encodeQueryParam(tenantId)
            + "/durable-tasks/branch";
    BranchDurableTaskRequest body = new BranchDurableTaskRequest(taskExternalId, nodeId, branchId);
    return transport.post(path, body, BranchResult.class);
  }

  @Override
  public List<RunDto> list(String workflowId, HatchetRunStatus status) {

    if (tenantId == null || tenantId.isBlank()) {
      throw new HatchetArgumentException(
          "tenantId must not be null or blank for list (tenant-scoped endpoint)");
    }

    StringBuilder path = new StringBuilder(128);
    path.append("/api/v1/stable/tenants/")
        .append(HatchetRestTransport.encodeQueryParam(tenantId))
        .append("/workflow-runs?only_tasks=false&since=2000-01-01T00:00:00Z");
    if (workflowId != null) {
      path.append("&workflow_id=").append(HatchetRestTransport.encodeQueryParam(workflowId));
    }
    if (status != null) {
      path.append("&status=").append(HatchetRestTransport.encodeQueryParam(status.name()));
    }
    log.info("[runs-list] tenantId={}, path={}", tenantId, path);
    WorkflowRunListResponse response = transport.get(path.toString(), WORKFLOW_RUN_LIST_TYPE_REF);
    log.info(
        "[runs-list] response rows count={}", response.rows() != null ? response.rows().size() : 0);

    return response.rows().stream()
        .map(
            r ->
                new RunDto(
                    r.metadata().id(),
                    r.workflowId(),
                    null,
                    HatchetRunStatus.valueOf(r.status()),
                    null,
                    null,
                    r.errorMessage(),
                    null,
                    null,
                    null))
        .collect(java.util.stream.Collectors.toList());
  }
}
