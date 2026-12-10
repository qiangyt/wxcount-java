/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("MetricsClient")
class MetricsClientTest {

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private MetricsClient metricsClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    metricsClient = new DefaultMetricsClient(transport);
  }

  @Nested
  @DisplayName("getWorkflowMetrics - get workflow metrics")
  class GetWorkflowMetricsTest {

    @Test
    @DisplayName("should return the metrics for the given workflow")
    void shouldReturnWorkflowMetrics() throws Exception {

      httpClient.setResponse(
          200,
          "{\"workflowId\":\"wf-001\",\"totalRuns\":100,\"completedRuns\":90,\"failedRuns\":5,\"avgDurationMs\":1234.5,\"p95DurationMs\":2000}");

      WorkflowMetricsDto result = metricsClient.getWorkflowMetrics("wf-001");

      assertThat(result).isNotNull();
      assertThat(result.workflowId()).isEqualTo("wf-001");
      assertThat(result.totalRuns()).isEqualTo(100L);
      assertThat(result.completedRuns()).isEqualTo(90L);
      assertThat(result.failedRuns()).isEqualTo(5L);
      assertThat(result.avgDurationMs()).isEqualTo(1234.5);
      assertThat(result.p95DurationMs()).isEqualTo(2000L);
    }

    @Test
    @DisplayName("non-existent workflow ID should throw an exception")
    void nonExistentWorkflowId_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"workflow not found\"}");

      assertThatThrownBy(() -> metricsClient.getWorkflowMetrics("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("getQueueMetrics - get queue metrics")
  class GetQueueMetricsTest {

    @Test
    @DisplayName("should return the metrics for the given queue")
    void shouldReturnQueueMetrics() throws Exception {

      httpClient.setResponse(
          200,
          "{\"queueName\":\"default\",\"totalTasks\":50,\"inProgressTasks\":10,\"queuedTasks\":40,\"avgWaitTimeMs\":500.0}");

      QueueMetricsDto result = metricsClient.getQueueMetrics("default");

      assertThat(result).isNotNull();
      assertThat(result.queueName()).isEqualTo("default");
      assertThat(result.totalTasks()).isEqualTo(50L);
      assertThat(result.inProgressTasks()).isEqualTo(10L);
      assertThat(result.queuedTasks()).isEqualTo(40L);
      assertThat(result.avgWaitTimeMs()).isEqualTo(500.0);
    }

    @Test
    @DisplayName("empty queue should return zero-valued metrics")
    void emptyQueue_shouldReturnZeroMetrics() throws Exception {

      httpClient.setResponse(
          200,
          "{\"queueName\":\"empty\",\"totalTasks\":0,\"inProgressTasks\":0,\"queuedTasks\":0,\"avgWaitTimeMs\":0.0}");

      QueueMetricsDto result = metricsClient.getQueueMetrics("empty");

      assertThat(result.totalTasks()).isEqualTo(0L);
      assertThat(result.inProgressTasks()).isEqualTo(0L);
      assertThat(result.queuedTasks()).isEqualTo(0L);
    }

    @Test
    @DisplayName("non-existent queue name should throw an exception")
    void nonExistentQueueName_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"queue not found\"}");

      assertThatThrownBy(() -> metricsClient.getQueueMetrics("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }
}
