/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import com.wxcount.hatchet.sdk.WorkflowDto;
import com.wxcount.hatchet.sdk.WorkflowsClient;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("WorkflowsClient")
class WorkflowsClientTest {

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private WorkflowsClient workflowsClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    workflowsClient = new DefaultWorkflowsClient(transport, "test-tenant-id");
  }

  @Nested
  @DisplayName("list - list all workflows for the tenant")
  class ListTest {

    @Test
    @DisplayName("should GET the tenant-scoped workflows endpoint and map rows")
    void shouldGetTenantScopedWorkflowList() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"metadata\":{\"id\":\"wf-001\",\"createdAt\":\"2026-01-01T00:00:00Z\","
              + "\"updatedAt\":\"2026-01-01T00:00:00Z\"},\"name\":\"workflow-one\","
              + "\"description\":\"first workflow\",\"isPaused\":false,"
              + "\"tenantId\":\"test-tenant-id\"},"
              + "{\"metadata\":{\"id\":\"wf-002\"},\"name\":\"workflow-two\","
              + "\"isPaused\":true,\"tenantId\":\"test-tenant-id\"}],"
              + "\"pagination\":{\"current_page\":0,\"next_page\":0,\"num_pages\":1}}");

      List<WorkflowDto> result = workflowsClient.list();

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("GET");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/test-tenant-id/workflows");
      assertThat(result).hasSize(2);
      assertThat(result.get(0).id()).isEqualTo("wf-001");
      assertThat(result.get(0).name()).isEqualTo("workflow-one");
      assertThat(result.get(0).description()).isEqualTo("first workflow");
      assertThat(result.get(0).isPaused()).isFalse();
      assertThat(result.get(0).tenantId()).isEqualTo("test-tenant-id");
      assertThat(result.get(1).isPaused()).isTrue();
    }

    @Test
    @DisplayName("empty list should return an empty collection")
    void emptyList_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(
          200, "{\"rows\":[],\"pagination\":{\"current_page\":0,\"next_page\":0,\"num_pages\":1}}");

      List<WorkflowDto> result = workflowsClient.list();

      assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("null tenantId should fail fast without sending a request")
    void nullTenantId_shouldThrowWithoutRequest() {
      WorkflowsClient client = new DefaultWorkflowsClient(transport, null);
      assertThatThrownBy(() -> client.list()).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("blank tenantId should fail fast without sending a request")
    void blankTenantId_shouldThrowWithoutRequest() {
      WorkflowsClient client = new DefaultWorkflowsClient(transport, " ");
      assertThatThrownBy(() -> client.list()).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }
  }

  @Nested
  @DisplayName("get - get a single workflow's details")
  class GetTest {

    @Test
    @DisplayName("should GET the non-tenant-scoped workflow endpoint and map the Workflow shape")
    void shouldGetWorkflowDetails() throws Exception {

      httpClient.setResponse(
          200,
          "{\"metadata\":{\"id\":\"wf-001\",\"createdAt\":\"2026-01-01T00:00:00Z\","
              + "\"updatedAt\":\"2026-01-01T00:00:00Z\"},\"name\":\"workflow-one\","
              + "\"description\":\"first workflow\",\"isPaused\":false,"
              + "\"tenantId\":\"test-tenant-id\"}");

      WorkflowDto result = workflowsClient.get("wf-001");

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("GET");
      assertThat(httpClient.getLastRequest().getRequestUri()).isEqualTo("/api/v1/workflows/wf-001");
      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("wf-001");
      assertThat(result.name()).isEqualTo("workflow-one");
      assertThat(result.description()).isEqualTo("first workflow");
      assertThat(result.isPaused()).isFalse();
      assertThat(result.tenantId()).isEqualTo("test-tenant-id");
    }

    @Test
    @DisplayName("null or blank workflowId should fail fast without sending a request")
    void nullOrBlankWorkflowId_shouldFailFast() {
      assertThatThrownBy(() -> workflowsClient.get(null))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> workflowsClient.get(" "))
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("non-existent ID should throw an exception")
    void nonExistentId_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"workflow not found\"}");

      assertThatThrownBy(() -> workflowsClient.get("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("delete - delete a workflow")
  class DeleteTest {

    @Test
    @DisplayName("should DELETE the non-tenant-scoped workflow endpoint")
    void shouldDeleteWorkflow() throws Exception {

      httpClient.setResponse(200, "{\"metadata\":{\"id\":\"wf-001\"},\"name\":\"workflow-one\"}");

      boolean result = workflowsClient.delete("wf-001");

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("DELETE");
      assertThat(httpClient.getLastRequest().getRequestUri()).isEqualTo("/api/v1/workflows/wf-001");
      assertThat(result).isTrue();
    }

    @Test
    @DisplayName("null or blank workflowId should fail fast without sending a request")
    void nullOrBlankWorkflowId_shouldFailFast() {
      assertThatThrownBy(() -> workflowsClient.delete(null))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> workflowsClient.delete(" "))
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }
  }
}
