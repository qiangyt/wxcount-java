/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import com.wxcount.hatchet.sdk.WorkerDto;
import com.wxcount.hatchet.sdk.WorkersClient;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("WorkersClient")
class WorkersClientTest {

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private WorkersClient workersClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    workersClient = new DefaultWorkersClient(transport, "test-tenant-id");
  }

  @Nested
  @DisplayName("list - list all workers for the tenant")
  class ListAllTest {

    @Test
    @DisplayName("should GET the tenant-scoped worker endpoint and map rows")
    void shouldGetTenantScopedWorkerList() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"metadata\":{\"id\":\"worker-001\"},\"name\":\"worker-1\","
              + "\"type\":\"TASK\",\"status\":\"ACTIVE\","
              + "\"lastHeartbeatAt\":\"2026-01-01T00:00:00Z\"},"
              + "{\"metadata\":{\"id\":\"worker-002\"},\"name\":\"worker-2\","
              + "\"type\":\"TASK\",\"status\":\"PAUSED\"}],"
              + "\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<WorkerDto> result = workersClient.list();

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("GET");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/test-tenant-id/worker");
      assertThat(result).hasSize(2);
      assertThat(result.get(0).id()).isEqualTo("worker-001");
      assertThat(result.get(0).name()).isEqualTo("worker-1");
      assertThat(result.get(0).status()).isEqualTo("ACTIVE");
      assertThat(result.get(0).lastHeartbeatAt()).isEqualTo("2026-01-01T00:00:00Z");
      assertThat(result.get(1).status()).isEqualTo("PAUSED");
    }

    @Test
    @DisplayName("empty list should return an empty collection")
    void emptyList_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(
          200, "{\"rows\":[],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<WorkerDto> result = workersClient.list();

      assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("null rows should return an empty collection")
    void nullRows_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(
          200, "{\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<WorkerDto> result = workersClient.list();

      assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("null tenantId should fail fast without sending a request")
    void nullTenantId_shouldThrowWithoutRequest() {
      WorkersClient client = new DefaultWorkersClient(transport, null);
      assertThatThrownBy(() -> client.list()).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("blank tenantId should fail fast without sending a request")
    void blankTenantId_shouldThrowWithoutRequest() {
      WorkersClient client = new DefaultWorkersClient(transport, " ");
      assertThatThrownBy(() -> client.list()).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }
  }

  @Nested
  @DisplayName("get - get a single worker's details")
  class GetTest {

    @Test
    @DisplayName("should GET the non-tenant-scoped worker endpoint and map the Worker shape")
    void shouldGetWorkerDetails() throws Exception {

      httpClient.setResponse(
          200,
          "{\"metadata\":{\"id\":\"worker-001\"},\"name\":\"worker-1\",\"type\":\"TASK\","
              + "\"status\":\"ACTIVE\",\"lastHeartbeatAt\":\"2026-01-01T00:00:00Z\","
              + "\"actions\":[\"step-one\"]}");

      WorkerDto result = workersClient.get("worker-001");

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("GET");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/workers/worker-001");
      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("worker-001");
      assertThat(result.name()).isEqualTo("worker-1");
      assertThat(result.status()).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("null or blank workerId should fail fast without sending a request")
    void nullOrBlankWorkerId_shouldFailFast() {
      assertThatThrownBy(() -> workersClient.get(null))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> workersClient.get(" ")).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("non-existent ID should throw an exception")
    void nonExistentId_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"worker not found\"}");

      assertThatThrownBy(() -> workersClient.get("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }
}
