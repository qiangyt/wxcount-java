/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import com.wxcount.hatchet.sdk.HatchetRunStatus;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.RestoreTaskResult;
import com.wxcount.hatchet.sdk.RunDto;
import com.wxcount.hatchet.sdk.RunsClient;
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
    @DisplayName("should GET the stable workflow-runs endpoint and map the run envelope")
    void shouldGetStableWorkflowRunDetails() throws Exception {

      httpClient.setResponse(
          200,
          "{\"run\":{\"metadata\":{\"id\":\"run-001\",\"createdAt\":\"2026-01-01T00:00:00Z\","
              + "\"updatedAt\":\"2026-01-01T00:00:01Z\"},\"status\":\"COMPLETED\","
              + "\"workflowId\":\"wf-001\",\"displayName\":\"run-001\","
              + "\"input\":{\"key\":\"value\"},\"output\":{\"result\":\"ok\"},"
              + "\"startedAt\":\"2026-01-01T00:00:00Z\",\"finishedAt\":\"2026-01-01T00:00:01Z\","
              + "\"parentTaskExternalId\":null},\"tasks\":[],\"taskEvents\":[],\"shape\":[]}");

      RunDto result = runsClient.get("run-001");

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("GET");
      assertThat(httpClient.getLastRequest().getUri().toString())
          .isEqualTo("http://localhost:8080/api/v1/stable/workflow-runs/run-001");
      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("run-001");
      assertThat(result.workflowId()).isEqualTo("wf-001");
      assertThat(result.status()).isEqualTo(HatchetRunStatus.COMPLETED);
    }

    @Test
    @DisplayName("failed run should map errorMessage and parentTaskExternalId")
    void failedRun_shouldMapErrorAndParent() throws Exception {

      httpClient.setResponse(
          200,
          "{\"run\":{\"metadata\":{\"id\":\"run-002\"},\"status\":\"FAILED\","
              + "\"workflowId\":\"wf-001\",\"displayName\":\"run-002\","
              + "\"errorMessage\":\"step timeout\",\"parentTaskExternalId\":\"parent-task-001\"},"
              + "\"tasks\":[],\"taskEvents\":[],\"shape\":[]}");

      RunDto result = runsClient.get("run-002");

      assertThat(result.status()).isEqualTo(HatchetRunStatus.FAILED);
      assertThat(result.error()).isEqualTo("step timeout");
      assertThat(result.parentId()).isEqualTo("parent-task-001");
    }

    @Test
    @DisplayName("null or blank runId should fail fast without sending a request")
    void nullOrBlankRunId_shouldFailFast() {
      assertThatThrownBy(() -> runsClient.get(null)).isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> runsClient.get(" ")).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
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
    @DisplayName("should return the status extracted from the stable run details")
    void shouldReturnStatusFromDetails() throws Exception {

      httpClient.setResponse(
          200,
          "{\"run\":{\"metadata\":{\"id\":\"run-001\"},\"status\":\"RUNNING\","
              + "\"workflowId\":\"wf-001\",\"displayName\":\"run-001\"},"
              + "\"tasks\":[],\"taskEvents\":[],\"shape\":[]}");

      HatchetRunStatus status = runsClient.getStatus("run-001");

      assertThat(status).isEqualTo(HatchetRunStatus.RUNNING);
    }

    @Test
    @DisplayName("cancelled status should map")
    void cancelledStatus_shouldMap() throws Exception {

      httpClient.setResponse(
          200,
          "{\"run\":{\"metadata\":{\"id\":\"run-001\"},\"status\":\"CANCELLED\","
              + "\"workflowId\":\"wf-001\",\"displayName\":\"run-001\"},"
              + "\"tasks\":[],\"taskEvents\":[],\"shape\":[]}");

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
    @DisplayName("should GET the tenant-scoped stable endpoint with required query params")
    void shouldGetTenantScopedEndpointWithRequiredParams() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"metadata\":{\"id\":\"run-001\"},\"status\":\"COMPLETED\"},{\"metadata\":{\"id\":\"run-002\"},\"status\":\"RUNNING\"}],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RunDto> result = runsClient.list(null, null);

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("GET");
      assertThat(httpClient.getLastRequest().getUri().toString())
          .isEqualTo(
              "http://localhost:8080/api/v1/stable/tenants/test-tenant-id/workflow-runs"
                  + "?only_tasks=false&since=2000-01-01T00:00:00Z");
      assertThat(result).hasSize(2);
      assertThat(result.get(0).id()).isEqualTo("run-001");
      assertThat(result.get(1).id()).isEqualTo("run-002");
    }

    @Test
    @DisplayName("workflow filter should use the v0.105.16 workflow_ids query key")
    void shouldFilterByWorkflowIdWithPluralKey() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"metadata\":{\"id\":\"run-001\"},\"status\":\"COMPLETED\",\"workflowId\":\"wf-001\"}],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RunDto> result = runsClient.list("wf-001", null);

      assertThat(httpClient.getLastRequest().getUri().toString())
          .isEqualTo(
              "http://localhost:8080/api/v1/stable/tenants/test-tenant-id/workflow-runs"
                  + "?only_tasks=false&since=2000-01-01T00:00:00Z&workflow_ids=wf-001");
      assertThat(result).hasSize(1);
      assertThat(result.get(0).workflowId()).isEqualTo("wf-001");
    }

    @Test
    @DisplayName("status filter should use the v0.105.16 statuses query key")
    void shouldFilterByStatusWithPluralKey() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"metadata\":{\"id\":\"run-001\"},\"status\":\"COMPLETED\"}],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RunDto> result = runsClient.list(null, HatchetRunStatus.COMPLETED);

      assertThat(httpClient.getLastRequest().getUri().toString())
          .isEqualTo(
              "http://localhost:8080/api/v1/stable/tenants/test-tenant-id/workflow-runs"
                  + "?only_tasks=false&since=2000-01-01T00:00:00Z&statuses=COMPLETED");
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

    @Test
    @DisplayName("null tenantId should fail fast without sending a request")
    void nullTenantId_shouldThrowWithoutRequest() {
      RunsClient client = new DefaultRunsClient(transport, null);
      assertThatThrownBy(() -> client.list(null, null))
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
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
