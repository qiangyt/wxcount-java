/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("RunsClient")
class RunsClientTest {

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private RunsClient runsClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    runsClient = new DefaultRunsClient(transport);
  }

  @Nested
  @DisplayName("get - get run details")
  class GetTest {

    @Test
    @DisplayName("should return the run details for the given ID")
    void shouldReturnRunDetails() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"run-001\",\"workflowId\":\"wf-001\",\"status\":\"COMPLETED\",\"input\":\"{\\\"key\\\":\\\"value\\\"}\"}");

      RunDto result = runsClient.get("run-001");

      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("run-001");
      assertThat(result.workflowId()).isEqualTo("wf-001");
      assertThat(result.status()).isEqualTo(HatchetRunStatus.COMPLETED);
    }

    @Test
    @DisplayName("non-existent ID should throw an exception")
    void nonExistentId_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"run not found\"}");

      assertThatThrownBy(() -> runsClient.get("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("getStatus - get run status")
  class GetStatusTest {

    @Test
    @DisplayName("should return QUEUED status")
    void shouldReturnQueuedStatus() throws Exception {

      httpClient.setResponse(200, "{\"id\":\"run-001\",\"status\":\"QUEUED\"}");

      HatchetRunStatus status = runsClient.getStatus("run-001");

      assertThat(status).isEqualTo(HatchetRunStatus.QUEUED);
    }

    @Test
    @DisplayName("should return RUNNING status")
    void shouldReturnRunningStatus() throws Exception {

      httpClient.setResponse(200, "{\"id\":\"run-001\",\"status\":\"RUNNING\"}");

      HatchetRunStatus status = runsClient.getStatus("run-001");

      assertThat(status).isEqualTo(HatchetRunStatus.RUNNING);
    }

    @Test
    @DisplayName("should return COMPLETED status")
    void shouldReturnCompletedStatus() throws Exception {

      httpClient.setResponse(200, "{\"id\":\"run-001\",\"status\":\"COMPLETED\"}");

      HatchetRunStatus status = runsClient.getStatus("run-001");

      assertThat(status).isEqualTo(HatchetRunStatus.COMPLETED);
    }

    @Test
    @DisplayName("should return FAILED status")
    void shouldReturnFailedStatus() throws Exception {

      httpClient.setResponse(200, "{\"id\":\"run-001\",\"status\":\"FAILED\"}");

      HatchetRunStatus status = runsClient.getStatus("run-001");

      assertThat(status).isEqualTo(HatchetRunStatus.FAILED);
    }

    @Test
    @DisplayName("should return CANCELLED status")
    void shouldReturnCancelledStatus() throws Exception {

      httpClient.setResponse(200, "{\"id\":\"run-001\",\"status\":\"CANCELLED\"}");

      HatchetRunStatus status = runsClient.getStatus("run-001");

      assertThat(status).isEqualTo(HatchetRunStatus.CANCELLED);
    }
  }

  @Nested
  @DisplayName("restore - restore an evicted durable task")
  class RestoreTest {

    @Test
    @DisplayName("should POST /api/v1/stable/tasks/{id}/restore and return requeued")
    void shouldRestoreEvictedTaskAndReturnRequeued() throws Exception {

      httpClient.setResponse(200, "{\"requeued\":true}");

      RestoreTaskResult result = runsClient.restore("task-external-001");

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("POST");
      assertThat(httpClient.getLastRequest().getUri().toString())
          .isEqualTo("http://localhost:8080/api/v1/stable/tasks/task-external-001/restore");
      assertThat(result.requeued()).isTrue();
    }

    @Test
    @DisplayName("returns requeued=false when the engine did not requeue")
    void shouldReturnRequeuedFalseWhenNotRequeued() throws Exception {

      httpClient.setResponse(200, "{\"requeued\":false}");

      RestoreTaskResult result = runsClient.restore("task-external-001");

      assertThat(result.requeued()).isFalse();
    }
  }

  @Nested
  @DisplayName("list - list runs")
  class ListTest {

    @BeforeEach
    void setUpList() {

      runsClient = new DefaultRunsClient(transport, "test-tenant-id");
    }

    @Test
    @DisplayName("should return all runs")
    void shouldReturnAllRuns() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"metadata\":{\"id\":\"run-001\"},\"status\":\"COMPLETED\"},{\"metadata\":{\"id\":\"run-002\"},\"status\":\"RUNNING\"}],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RunDto> result = runsClient.list(null, null);

      assertThat(result).hasSize(2);
      assertThat(result.get(0).id()).isEqualTo("run-001");
      assertThat(result.get(1).id()).isEqualTo("run-002");
    }

    @Test
    @DisplayName("filtering by workflow ID should return related runs")
    void shouldFilterByWorkflowId() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"metadata\":{\"id\":\"run-001\"},\"status\":\"COMPLETED\",\"workflowId\":\"wf-001\"}],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RunDto> result = runsClient.list("wf-001", null);

      assertThat(result).hasSize(1);
      assertThat(result.get(0).workflowId()).isEqualTo("wf-001");
    }

    @Test
    @DisplayName("filtering by status should return matching runs")
    void shouldFilterByStatus() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"metadata\":{\"id\":\"run-001\"},\"status\":\"COMPLETED\"}],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RunDto> result = runsClient.list(null, HatchetRunStatus.COMPLETED);

      assertThat(result).hasSize(1);
      assertThat(result.get(0).status()).isEqualTo(HatchetRunStatus.COMPLETED);
    }

    @Test
    @DisplayName("empty list should return an empty collection")
    void emptyList_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(
          200, "{\"rows\":[],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RunDto> result = runsClient.list(null, null);

      assertThat(result).isEmpty();
    }
  }

  @Nested
  @DisplayName("subscribeToStream - subscribe to stream events")
  class SubscribeToStreamTest {

    @Test
    @DisplayName("should throw HatchetStateException when gRPC streaming is not implemented")
    void grpcNotImplemented_shouldThrowHatchetStateException() {

      assertThatThrownBy(() -> runsClient.subscribeToStream("run-001"))
          .isInstanceOf(HatchetStateException.class)
          .hasMessageContaining("gRPC streaming");
    }
  }

  @Nested
  @DisplayName("branchDurableTask - branch durable task (fail-fast when tenantId not configured)")
  class BranchDurableTaskTest {

    @Test
    @DisplayName(
        "should throw HatchetArgumentException when tenantId is not injected (tenant-scoped endpoint cannot build path)")
    void tenantIdNotConfigured_shouldThrowHatchetArgumentException() {

      assertThatThrownBy(() -> runsClient.branchDurableTask("task-external-001", 10L, 1L))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("tenantId");
    }
  }
}
