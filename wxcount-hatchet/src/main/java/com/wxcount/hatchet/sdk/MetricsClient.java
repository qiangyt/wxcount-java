package com.wxcount.hatchet.sdk;

public interface MetricsClient {

  WorkflowMetricsDto getWorkflowMetrics(String workflowId);

  QueueMetricsDto getQueueMetrics(String queueName);
}
