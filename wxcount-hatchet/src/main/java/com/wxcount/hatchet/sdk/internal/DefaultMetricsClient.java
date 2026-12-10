/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.MetricsClient;
import com.wxcount.hatchet.sdk.StepRunQueueMetricsDto;
import com.wxcount.hatchet.sdk.WorkflowMetricsDto;
import com.wxcount.hatchet.sdk.WorkflowRunsMetricsDto;

public final class DefaultMetricsClient implements MetricsClient {

  private final HatchetRestTransport transport;
  private final String tenantId;

  public DefaultMetricsClient(HatchetRestTransport transport, String tenantId) {
    this.transport = transport;
    this.tenantId = tenantId;
  }

  @Override
  public WorkflowMetricsDto getWorkflowMetrics(String workflowId) {
    if (workflowId == null || workflowId.isBlank()) {
      throw new HatchetArgumentException("workflowId must not be null or blank");
    }

    return transport.get(
        "/api/v1/workflows/" + HatchetRestTransport.encodeQueryParam(workflowId) + "/metrics",
        WorkflowMetricsDto.class);
  }

  @Override
  public WorkflowRunsMetricsDto getRunsMetrics(String workflowId) {
    requireTenantId("runs metrics");

    StringBuilder path = new StringBuilder(96);
    path.append("/api/v1/tenants/")
        .append(HatchetRestTransport.encodeQueryParam(tenantId))
        .append("/workflows/runs/metrics");
    if (workflowId != null) {

      path.append("?workflowId=").append(HatchetRestTransport.encodeQueryParam(workflowId));
    }
    return transport.get(path.toString(), WorkflowRunsMetricsDto.class);
  }

  @Override
  public StepRunQueueMetricsDto getStepRunQueueMetrics() {
    requireTenantId("step-run queue metrics");

    return transport.get(
        "/api/v1/tenants/"
            + HatchetRestTransport.encodeQueryParam(tenantId)
            + "/step-run-queue-metrics",
        StepRunQueueMetricsDto.class);
  }

  private void requireTenantId(String forWhat) {
    HatchetRestTransport.requireTenantId(tenantId, forWhat);
  }
}
