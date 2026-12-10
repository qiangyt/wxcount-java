/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import com.wxcount.hatchet.sdk.ScheduleBulkDeleteResult;
import com.wxcount.hatchet.sdk.ScheduleCreateOpts;
import com.wxcount.hatchet.sdk.ScheduleDto;
import com.wxcount.hatchet.sdk.SchedulesClient;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("SchedulesClient")
class SchedulesClientTest {

  private static final String TENANT_ID = "test-tenant-id";

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private SchedulesClient schedulesClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    schedulesClient = new DefaultSchedulesClient(transport, TENANT_ID);
  }

  @Nested
  @DisplayName("create - create scheduled run")
  class CreateTest {

    @Test
    @DisplayName("should POST to tenant-scoped workflow scheduled endpoint")
    void shouldPostToTenantScopedEndpoint() throws Exception {

      httpClient.setResponse(
          200,
          "{\"metadata\":{\"id\":\"sch-001\",\"createdAt\":\"2026-01-01T00:00:00Z\","
              + "\"updatedAt\":\"2026-01-01T00:00:00Z\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowVersionId\":\"wv-001\",\"workflowId\":\"wf-001\","
              + "\"workflowName\":\"weekly-report\",\"triggerAt\":\"2026-01-05T09:00:00Z\","
              + "\"input\":{},\"additionalMetadata\":{},\"method\":\"DEFAULT\"}");

      ScheduleCreateOpts opts = new ScheduleCreateOpts("2026-01-05T09:00:00Z");
      ScheduleDto result = schedulesClient.create("weekly-report", opts);

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("POST");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/" + TENANT_ID + "/workflows/weekly-report/scheduled");
      assertThat(result.id()).isEqualTo("sch-001");
      assertThat(result.workflowId()).isEqualTo("wf-001");
      assertThat(result.workflowName()).isEqualTo("weekly-report");
      assertThat(result.triggerAt()).isEqualTo("2026-01-05T09:00:00Z");
    }

    @Test
    @DisplayName("HTTP 5xx should throw HatchetRpcException")
    void http5xx_shouldThrowHatchetRpcException() {

      httpClient.setResponse(500, "{\"error\":\"internal server error\"}");

      ScheduleCreateOpts opts = new ScheduleCreateOpts("2026-01-05T09:00:00Z");
      assertThatThrownBy(() -> schedulesClient.create("weekly-report", opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("500");
    }
  }

  @Nested
  @DisplayName("list - list scheduled runs")
  class ListTest {

    @Test
    @DisplayName("should GET the tenant-level scheduled endpoint and unwrap rows")
    void shouldGetTenantLevelEndpointAndUnwrapRows() throws Exception {

      httpClient.setResponse(
          200,
          "{\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1},"
              + "\"rows\":["
              + "{\"metadata\":{\"id\":\"sch-001\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowId\":\"wf-001\",\"workflowName\":\"daily-report\","
              + "\"triggerAt\":\"2026-01-02T00:00:00Z\",\"method\":\"DEFAULT\"},"
              + "{\"metadata\":{\"id\":\"sch-002\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowId\":\"wf-001\",\"workflowName\":\"weekly-report\","
              + "\"triggerAt\":\"2026-01-05T09:00:00Z\",\"method\":\"DEFAULT\"}]}");

      List<ScheduleDto> result = schedulesClient.list();

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("GET");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/" + TENANT_ID + "/workflows/scheduled");
      assertThat(result).hasSize(2);
      assertThat(result.get(0).id()).isEqualTo("sch-001");
      assertThat(result.get(0).triggerAt()).isEqualTo("2026-01-02T00:00:00Z");
      assertThat(result.get(1).id()).isEqualTo("sch-002");
    }

    @Test
    @DisplayName("should filter by workflowId query parameter")
    void shouldFilterByWorkflowId() throws Exception {

      httpClient.setResponse(
          200,
          "{\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1},"
              + "\"rows\":[{\"metadata\":{\"id\":\"sch-001\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowId\":\"wf-001\",\"workflowName\":\"daily-report\","
              + "\"triggerAt\":\"2026-01-02T00:00:00Z\"}]}");

      List<ScheduleDto> result = schedulesClient.list("wf-001");

      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/" + TENANT_ID + "/workflows/scheduled?workflowId=wf-001");
      assertThat(result).hasSize(1);
      assertThat(result.get(0).workflowId()).isEqualTo("wf-001");
    }
  }

  @Nested
  @DisplayName("get - get a single scheduled run")
  class GetTest {

    @Test
    @DisplayName("should GET the tenant-scoped scheduled run by ID")
    void shouldGetScheduledRunById() throws Exception {

      httpClient.setResponse(
          200,
          "{\"metadata\":{\"id\":\"sch-001\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowId\":\"wf-002\",\"workflowName\":\"monthly-cleanup\","
              + "\"triggerAt\":\"2026-02-01T02:00:00Z\"}");

      ScheduleDto result = schedulesClient.get("sch-001");

      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/" + TENANT_ID + "/workflows/scheduled/sch-001");
      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("sch-001");
      assertThat(result.workflowName()).isEqualTo("monthly-cleanup");
    }

    @Test
    @DisplayName("non-existent ID should throw an exception")
    void nonExistentId_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"scheduled run not found\"}");

      assertThatThrownBy(() -> schedulesClient.get("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("update - reschedule a scheduled run")
  class UpdateTest {

    @Test
    @DisplayName("should PATCH the scheduled run with new triggerAt")
    void shouldPatchTriggerAt() throws Exception {

      httpClient.setResponse(
          200,
          "{\"metadata\":{\"id\":\"sch-001\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowId\":\"wf-001\",\"workflowName\":\"daily-report\","
              + "\"triggerAt\":\"2026-01-09T09:00:00Z\"}");

      ScheduleDto result = schedulesClient.update("sch-001", "2026-01-09T09:00:00Z");

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("PATCH");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/" + TENANT_ID + "/workflows/scheduled/sch-001");
      assertThat(result.triggerAt()).isEqualTo("2026-01-09T09:00:00Z");
    }
  }

  @Nested
  @DisplayName("delete - delete a scheduled run")
  class DeleteTest {

    @Test
    @DisplayName("should DELETE the tenant-scoped scheduled run by ID")
    void shouldDeleteScheduledRun() throws Exception {

      httpClient.setResponse(200, "{}");

      boolean result = schedulesClient.delete("sch-001");

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("DELETE");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/" + TENANT_ID + "/workflows/scheduled/sch-001");
      assertThat(result).isTrue();
    }

    @Test
    @DisplayName("deleting a non-existent scheduled run should throw an exception")
    void deleteNonExistent_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"scheduled run not found\"}");

      assertThatThrownBy(() -> schedulesClient.delete("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("bulkDelete - bulk delete scheduled runs")
  class BulkDeleteTest {

    @Test
    @DisplayName("should POST ids to the tenant-scoped bulk-delete endpoint")
    void shouldPostIdsToBulkDeleteEndpoint() throws Exception {

      httpClient.setResponse(200, "{\"deletedIds\":[\"sch-001\",\"sch-002\"],\"errors\":[]}");

      ScheduleBulkDeleteResult result = schedulesClient.bulkDelete(List.of("sch-001", "sch-002"));

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("POST");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/" + TENANT_ID + "/workflows/scheduled/bulk-delete");
      String body =
          httpClient.getLastRequest().getEntity() == null
              ? ""
              : org.apache.hc.core5.http.io.entity.EntityUtils.toString(
                  httpClient.getLastRequest().getEntity());
      assertThat(body).isEqualTo("{\"scheduledWorkflowRunIds\":[\"sch-001\",\"sch-002\"]}");
      assertThat(result.deletedIds()).containsExactly("sch-001", "sch-002");
      assertThat(result.errors()).isEmpty();
    }

    @Test
    @DisplayName("per-id errors should be surfaced in the result")
    void perIdErrors_shouldBeSurfaced() throws Exception {

      httpClient.setResponse(
          200,
          "{\"deletedIds\":[\"sch-001\"],"
              + "\"errors\":[{\"id\":\"sch-002\",\"error\":\"not found\"}]}");

      ScheduleBulkDeleteResult result = schedulesClient.bulkDelete(List.of("sch-001", "sch-002"));

      assertThat(result.deletedIds()).containsExactly("sch-001");
      assertThat(result.errors()).hasSize(1);
      assertThat(result.errors().get(0).id()).isEqualTo("sch-002");
      assertThat(result.errors().get(0).error()).isEqualTo("not found");
    }

    @Test
    @DisplayName("null or empty ids should fail fast without sending a request")
    void nullOrEmptyIds_shouldFailFast() {
      assertThatThrownBy(() -> schedulesClient.bulkDelete(null))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> schedulesClient.bulkDelete(List.of()))
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("more than 500 ids should fail fast (OpenAPI maxItems)")
    void over500Ids_shouldFailFast() {
      List<String> ids =
          java.util.stream.Stream.generate(() -> "sch")
              .limit(501)
              .collect(java.util.stream.Collectors.toList());
      assertThatThrownBy(() -> schedulesClient.bulkDelete(ids))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("500");
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("null tenantId should fail fast without sending a request")
    void nullTenantId_shouldFailFast() {
      SchedulesClient client = new DefaultSchedulesClient(transport, null);
      assertThatThrownBy(() -> client.bulkDelete(List.of("sch-001")))
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }
  }

  @Nested
  @DisplayName("fail-fast - tenantId must be configured")
  class FailFastTest {

    @Test
    @DisplayName("null tenantId should throw HatchetArgumentException without sending a request")
    void nullTenantId_shouldThrowWithoutRequest() {
      SchedulesClient client = new DefaultSchedulesClient(transport, null);
      assertThatThrownBy(() -> client.list()).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("blank tenantId should throw HatchetArgumentException without sending a request")
    void blankTenantId_shouldThrowWithoutRequest() {
      SchedulesClient client = new DefaultSchedulesClient(transport, "");
      assertThatThrownBy(() -> client.create("wf", new ScheduleCreateOpts("2026-01-05T09:00:00Z")))
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("all methods should fail fast when tenantId is missing")
    void allMethods_shouldFailFast() {
      SchedulesClient client = new DefaultSchedulesClient(transport, null);
      assertThatThrownBy(() -> client.get("sch-001")).isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> client.update("sch-001", "2026-01-05T09:00:00Z"))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> client.delete("sch-001"))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> client.list("wf-001")).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }
  }
}
