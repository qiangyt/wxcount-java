/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.BranchResult;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.RestoreTaskResult;
import com.wxcount.hatchet.sdk.RunsClient;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("HatchetEvictionRestore - restore / branchDurableTask")
class HatchetEvictionRestoreTest {

  private static final String TENANT_ID = "tenant-001";

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private RunsClient runsClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);

    runsClient = new DefaultRunsClient(transport, TENANT_ID);
  }

  private static String requestBody(ClassicHttpRequest request) throws Exception {
    if (request.getEntity() == null) {
      return "";
    }
    return EntityUtils.toString(request.getEntity());
  }

  @Nested
  @DisplayName("restore(taskExternalId) - restore an evicted durable task")
  class RestoreTest {

    @Test
    @DisplayName(
        "success: POST /api/v1/stable/tasks/{taskExternalId}/restore, returns requeued=true")
    void shouldPostToTaskRestorePathAndReturnRequeued() throws Exception {

      httpClient.setResponse(200, "{\"requeued\":true}");

      RestoreTaskResult result = runsClient.restore("task-external-001");

      assertThat(httpClient.lastRequest).isNotNull();
      assertThat(httpClient.lastRequest.getMethod()).isEqualTo("POST");
      assertThat(httpClient.lastRequest.getUri().toString())
          .isEqualTo("http://localhost:8080/api/v1/stable/tasks/task-external-001/restore");

      assertThat(result).isNotNull();
      assertThat(result.requeued()).isTrue();
    }

    @Test
    @DisplayName("returns requeued=false when the engine did not requeue")
    void shouldReturnRequeuedFalseWhenNotRequeued() throws Exception {

      httpClient.setResponse(200, "{\"requeued\":false}");

      RestoreTaskResult result = runsClient.restore("task-external-001");

      assertThat(result.requeued()).isFalse();
    }

    @Test
    @DisplayName("fail-fast when taskExternalId is null (HatchetArgumentException)")
    void nullTaskExternalId_shouldThrowHatchetArgumentException() {
      assertThatThrownBy(() -> runsClient.restore(null))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("taskExternalId");
    }

    @Test
    @DisplayName("fail-fast when taskExternalId is blank (HatchetArgumentException)")
    void blankTaskExternalId_shouldThrowHatchetArgumentException() {
      assertThatThrownBy(() -> runsClient.restore("   "))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("taskExternalId");
    }

    @Test
    @DisplayName("HTTP 4xx/5xx mapped to HatchetRpcException (with status code and body)")
    void httpError_shouldThrowHatchetRpcException() {

      httpClient.setResponse(404, "{\"errors\":[{\"message\":\"task not found\"}]}");

      assertThatThrownBy(() -> runsClient.restore("task-external-001"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404")
          .hasMessageContaining("task not found");
    }

    @Test
    @DisplayName(
        "idempotency: multiple calls with the same taskExternalId each POST (restore idempotency is guaranteed by the engine, client does not dedupe)")
    void idempotentMultipleCalls_shouldPostEveryTime() throws Exception {

      httpClient.setResponse(200, "{\"requeued\":true}");

      runsClient.restore("task-external-001");
      ClassicHttpRequest firstRequest = httpClient.lastRequest;
      runsClient.restore("task-external-001");
      ClassicHttpRequest secondRequest = httpClient.lastRequest;
      runsClient.restore("task-external-001");
      ClassicHttpRequest thirdRequest = httpClient.lastRequest;

      assertThat(firstRequest.getMethod()).isEqualTo("POST");
      assertThat(secondRequest.getMethod()).isEqualTo("POST");
      assertThat(thirdRequest.getMethod()).isEqualTo("POST");
      assertThat(firstRequest.getUri().toString())
          .isEqualTo("http://localhost:8080/api/v1/stable/tasks/task-external-001/restore");
      assertThat(secondRequest.getUri().toString())
          .isEqualTo("http://localhost:8080/api/v1/stable/tasks/task-external-001/restore");
      assertThat(thirdRequest.getUri().toString())
          .isEqualTo("http://localhost:8080/api/v1/stable/tasks/task-external-001/restore");
    }
  }

  @Nested
  @DisplayName("branchDurableTask(taskExternalId, nodeId, branchId) - branch-replay durable task")
  class BranchDurableTaskTest {

    @Test
    @DisplayName(
        "success: POST /api/v1/stable/tenants/{tenant}/durable-tasks/branch, body contains taskExternalId/nodeId/branchId")
    void shouldPostToBranchPathWithRequestBody() throws Exception {

      httpClient.setResponse(
          200, "{\"taskExternalId\":\"task-external-001\",\"nodeId\":42,\"branchId\":7}");

      BranchResult result = runsClient.branchDurableTask("task-external-001", 10L, 1L);

      assertThat(httpClient.lastRequest).isNotNull();
      assertThat(httpClient.lastRequest.getMethod()).isEqualTo("POST");
      assertThat(httpClient.lastRequest.getUri().toString())
          .isEqualTo(
              "http://localhost:8080/api/v1/stable/tenants/" + TENANT_ID + "/durable-tasks/branch");

      String body = requestBody(httpClient.lastRequest);
      assertThat(body).contains("\"taskExternalId\":\"task-external-001\"");
      assertThat(body).contains("\"nodeId\":10");
      assertThat(body).contains("\"branchId\":1");

      assertThat(result).isNotNull();
      assertThat(result.taskExternalId()).isEqualTo("task-external-001");
      assertThat(result.nodeId()).isEqualTo(42L);
      assertThat(result.branchId()).isEqualTo(7L);
    }

    @Test
    @DisplayName(
        "response coordinates may differ from the request (engine decides the new branch coordinates)")
    void shouldReturnNewBranchCoordinates() throws Exception {

      httpClient.setResponse(
          200, "{\"taskExternalId\":\"task-external-001\",\"nodeId\":99,\"branchId\":5}");

      BranchResult result = runsClient.branchDurableTask("task-external-001", 10L, 1L);

      assertThat(result.nodeId()).isEqualTo(99L);
      assertThat(result.branchId()).isEqualTo(5L);
    }

    @Test
    @DisplayName("fail-fast when taskExternalId is null (HatchetArgumentException)")
    void nullTaskExternalId_shouldThrowHatchetArgumentException() {
      assertThatThrownBy(() -> runsClient.branchDurableTask(null, 10L, 1L))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("taskExternalId");
    }

    @Test
    @DisplayName("fail-fast when taskExternalId is blank (HatchetArgumentException)")
    void blankTaskExternalId_shouldThrowHatchetArgumentException() {
      assertThatThrownBy(() -> runsClient.branchDurableTask("", 10L, 1L))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("taskExternalId");
    }

    @Test
    @DisplayName("HTTP 4xx/5xx mapped to HatchetRpcException")
    void httpError_shouldThrowHatchetRpcException() {

      httpClient.setResponse(403, "{\"errors\":[{\"message\":\"forbidden\"}]}");

      assertThatThrownBy(() -> runsClient.branchDurableTask("task-external-001", 10L, 1L))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("403")
          .hasMessageContaining("forbidden");
    }

    @Test
    @DisplayName("fail-fast when tenantId is not configured (null/blank): cannot build path")
    void tenantIdNotConfigured_shouldFailFast() {

      RunsClient noTenantClient = new DefaultRunsClient(transport);

      assertThatThrownBy(() -> noTenantClient.branchDurableTask("task-external-001", 10L, 1L))
          .isInstanceOfAny(HatchetStateException.class, HatchetArgumentException.class)
          .hasMessageContaining("tenantId");
    }
  }
}
