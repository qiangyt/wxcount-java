/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

public interface MetricsClient {

  WorkflowMetricsDto getWorkflowMetrics(String workflowId);

  WorkflowRunsMetricsDto getRunsMetrics(String workflowId);

  StepRunQueueMetricsDto getStepRunQueueMetrics();
}
