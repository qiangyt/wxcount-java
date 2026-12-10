/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public interface MetricsClient {

  WorkflowMetricsDto getWorkflowMetrics(String workflowId);

  QueueMetricsDto getQueueMetrics(String queueName);
}
