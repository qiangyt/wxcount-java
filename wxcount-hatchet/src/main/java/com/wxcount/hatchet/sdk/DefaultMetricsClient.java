/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public final class DefaultMetricsClient implements MetricsClient {

  private final HatchetRestTransport transport;

  public DefaultMetricsClient(HatchetRestTransport transport) {
    this.transport = transport;
  }

  @Override
  public WorkflowMetricsDto getWorkflowMetrics(String workflowId) {
    return transport.get("/api/v1/metrics/workflows/" + workflowId, WorkflowMetricsDto.class);
  }

  @Override
  public QueueMetricsDto getQueueMetrics(String queueName) {
    return transport.get("/api/v1/metrics/queues/" + queueName, QueueMetricsDto.class);
  }
}
