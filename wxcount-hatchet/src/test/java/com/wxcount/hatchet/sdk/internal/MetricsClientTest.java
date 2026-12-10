/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import com.wxcount.hatchet.sdk.MetricsClient;
import com.wxcount.hatchet.sdk.StepRunQueueMetricsDto;
import com.wxcount.hatchet.sdk.WorkflowMetricsDto;
import com.wxcount.hatchet.sdk.WorkflowRunsMetricsDto;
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
    metricsClient = new DefaultMetricsClient(transport, "test-tenant-id");
  }

  @Nested
  @DisplayName("getWorkflowMetrics - concurrency group metrics for a workflow")
  class GetWorkflowMetricsTest {

    @Test
    @DisplayName("should GET the workflow-scoped metrics endpoint")
    void shouldGetWorkflowScopedMetrics() throws Exception {

      httpClient.setResponse(200, "{\"groupKeyRunsCount\":7,\"groupKeyCount\":3}");

      WorkflowMetricsDto result = metricsClient.getWorkflowMetrics("wf-001");

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("GET");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/workflows/wf-001/metrics");
      assertThat(result.groupKeyRunsCount()).isEqualTo(7L);
      assertThat(result.groupKeyCount()).isEqualTo(3L);
    }

    @Test
    @DisplayName("null or blank workflowId should fail fast without sending a request")
    void nullOrBlankWorkflowId_shouldFailFast() {
      assertThatThrownBy(() -> metricsClient.getWorkflowMetrics(null))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> metricsClient.getWorkflowMetrics(" "))
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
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
  @DisplayName("getRunsMetrics - run counts by status for the tenant")
  class GetRunsMetricsTest {

    @Test
    @DisplayName("should GET the tenant-scoped runs metrics endpoint")
    void shouldGetTenantScopedRunsMetrics() throws Exception {

      httpClient.setResponse(
          200,
          "{\"counts\":{\"PENDING\":1,\"RUNNING\":2,\"SUCCEEDED\":10,\"FAILED\":3,"
              + "\"QUEUED\":4,\"CANCELLED\":5}}");

      WorkflowRunsMetricsDto result = metricsClient.getRunsMetrics(null);

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("GET");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/test-tenant-id/workflows/runs/metrics");
      assertThat(result.counts().pending()).isEqualTo(1L);
      assertThat(result.counts().running()).isEqualTo(2L);
      assertThat(result.counts().succeeded()).isEqualTo(10L);
      assertThat(result.counts().failed()).isEqualTo(3L);
      assertThat(result.counts().queued()).isEqualTo(4L);
      assertThat(result.counts().cancelled()).isEqualTo(5L);
    }

    @Test
    @DisplayName("workflow filter should append the workflowId query key")
    void shouldAppendWorkflowIdQuery() throws Exception {

      httpClient.setResponse(200, "{\"counts\":{\"SUCCEEDED\":1}}");

      metricsClient.getRunsMetrics("wf-001");

      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/test-tenant-id/workflows/runs/metrics?workflowId=wf-001");
    }

    @Test
    @DisplayName("null tenantId should fail fast without sending a request")
    void nullTenantId_shouldThrowWithoutRequest() {
      MetricsClient client = new DefaultMetricsClient(transport, null);
      assertThatThrownBy(() -> client.getRunsMetrics(null))
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }
  }

  @Nested
  @DisplayName("getStepRunQueueMetrics - queue depths for the tenant")
  class GetStepRunQueueMetricsTest {

    @Test
    @DisplayName("should GET the tenant-scoped step-run-queue-metrics endpoint")
    void shouldGetStepRunQueueMetrics() throws Exception {

      httpClient.setResponse(
          200, "{\"queues\":{\"default\":3,\"workflow-one\":{\"key-a\":1,\"key-b\":2}}}");

      StepRunQueueMetricsDto result = metricsClient.getStepRunQueueMetrics();

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("GET");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/test-tenant-id/step-run-queue-metrics");
      assertThat(result.queues()).containsEntry("default", 3);
      assertThat(result.queues()).containsKey("workflow-one");
    }

    @Test
    @DisplayName("empty queues should deserialize to an empty map")
    void emptyQueues_shouldReturnEmptyMap() throws Exception {

      httpClient.setResponse(200, "{\"queues\":{}}");

      StepRunQueueMetricsDto result = metricsClient.getStepRunQueueMetrics();

      assertThat(result.queues()).isEmpty();
    }

    @Test
    @DisplayName("null tenantId should fail fast without sending a request")
    void nullTenantId_shouldThrowWithoutRequest() {
      MetricsClient client = new DefaultMetricsClient(transport, null);
      assertThatThrownBy(() -> client.getStepRunQueueMetrics())
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }
  }
}
