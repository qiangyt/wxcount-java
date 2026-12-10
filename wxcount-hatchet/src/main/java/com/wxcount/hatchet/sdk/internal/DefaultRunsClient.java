/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.BranchResult;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRunStatus;
import com.wxcount.hatchet.sdk.RestoreTaskResult;
import com.wxcount.hatchet.sdk.RunDto;
import com.wxcount.hatchet.sdk.RunsClient;
import com.wxcount.hatchet.sdk.WorkflowRunDetailsResponse;
import com.wxcount.hatchet.sdk.WorkflowRunListResponse;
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
    if (runId == null || runId.isBlank()) {
      throw new HatchetArgumentException("runId must not be null or blank");
    }

    WorkflowRunDetailsResponse response =
        transport.get(
            "/api/v1/stable/workflow-runs/" + HatchetRestTransport.encodeQueryParam(runId),
            WorkflowRunDetailsResponse.class);

    WorkflowRunDetailsResponse.WorkflowRunDetail run = response.run();
    return new RunDto(
        run.metadata().id(),
        run.workflowId(),
        run.parentTaskExternalId(),
        HatchetRunStatus.valueOf(run.status()),
        null,
        null,
        run.errorMessage(),
        null,
        null,
        null);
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

    HatchetRestTransport.requireTenantId(tenantId, "branchDurableTask");
    String path =
        "/api/v1/stable/tenants/"
            + HatchetRestTransport.encodeQueryParam(tenantId)
            + "/durable-tasks/branch";
    BranchDurableTaskRequest body = new BranchDurableTaskRequest(taskExternalId, nodeId, branchId);
    return transport.post(path, body, BranchResult.class);
  }

  @Override
  public List<RunDto> list(String workflowId, HatchetRunStatus status) {
    HatchetRestTransport.requireTenantId(tenantId, "runs list");

    StringBuilder path = new StringBuilder(128);
    path.append("/api/v1/stable/tenants/")
        .append(HatchetRestTransport.encodeQueryParam(tenantId))
        .append("/workflow-runs?only_tasks=false&since=2000-01-01T00:00:00Z");
    if (workflowId != null) {

      path.append("&workflow_ids=").append(HatchetRestTransport.encodeQueryParam(workflowId));
    }
    if (status != null) {

      path.append("&statuses=").append(HatchetRestTransport.encodeQueryParam(status.name()));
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
