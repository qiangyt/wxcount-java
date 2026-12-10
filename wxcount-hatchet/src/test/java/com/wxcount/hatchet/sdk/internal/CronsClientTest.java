/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.CronCreateOpts;
import com.wxcount.hatchet.sdk.CronDto;
import com.wxcount.hatchet.sdk.CronsClient;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("CronsClient")
class CronsClientTest {

  private static final String TENANT_ID = "test-tenant-id";

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private CronsClient cronsClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    cronsClient = new DefaultCronsClient(transport, TENANT_ID);
  }

  @Nested
  @DisplayName("create - create cron trigger")
  class CreateTest {

    @Test
    @DisplayName("should POST to tenant-scoped workflow crons endpoint and return the cron")
    void shouldPostToTenantScopedEndpoint() throws Exception {

      httpClient.setResponse(
          200,
          "{\"metadata\":{\"id\":\"cron-001\",\"createdAt\":\"2026-01-01T00:00:00Z\","
              + "\"updatedAt\":\"2026-01-01T00:00:00Z\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowVersionId\":\"wv-001\",\"workflowId\":\"wf-001\","
              + "\"workflowName\":\"daily-workflow\",\"cron\":\"0 0 * * *\",\"name\":\"daily-job\","
              + "\"input\":{},\"additionalMetadata\":{},\"enabled\":true,\"method\":\"DEFAULT\"}");

      CronCreateOpts opts = new CronCreateOpts("daily-job", "0 0 * * *");
      CronDto result = cronsClient.create("daily-workflow", opts);

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("POST");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/" + TENANT_ID + "/workflows/daily-workflow/crons");
      assertThat(result.id()).isEqualTo("cron-001");
      assertThat(result.name()).isEqualTo("daily-job");
      assertThat(result.workflowId()).isEqualTo("wf-001");
      assertThat(result.workflowName()).isEqualTo("daily-workflow");
      assertThat(result.cron()).isEqualTo("0 0 * * *");
      assertThat(result.enabled()).isTrue();
    }

    @Test
    @DisplayName("HTTP 4xx should throw HatchetRpcException")
    void http4xx_shouldThrowHatchetRpcException() {

      httpClient.setResponse(400, "{\"error\":\"invalid cron expression\"}");

      CronCreateOpts opts = new CronCreateOpts("bad-job", "invalid-cron");
      assertThatThrownBy(() -> cronsClient.create("daily-workflow", opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("400");
    }
  }

  @Nested
  @DisplayName("list - list cron triggers (tenant-level)")
  class ListTest {

    @Test
    @DisplayName("should GET the tenant-level crons endpoint and unwrap rows")
    void shouldGetTenantLevelEndpointAndUnwrapRows() throws Exception {

      httpClient.setResponse(
          200,
          "{\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1},"
              + "\"rows\":["
              + "{\"metadata\":{\"id\":\"cron-001\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowId\":\"wf-001\",\"workflowName\":\"daily-workflow\","
              + "\"cron\":\"0 0 * * *\",\"name\":\"daily-job\",\"enabled\":true},"
              + "{\"metadata\":{\"id\":\"cron-002\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowId\":\"wf-001\",\"workflowName\":\"hourly-workflow\","
              + "\"cron\":\"0 * * * *\",\"name\":\"hourly-job\",\"enabled\":true}]}");

      List<CronDto> result = cronsClient.list();

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("GET");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/" + TENANT_ID + "/workflows/crons");
      assertThat(result).hasSize(2);
      assertThat(result.get(0).id()).isEqualTo("cron-001");
      assertThat(result.get(0).name()).isEqualTo("daily-job");
      assertThat(result.get(1).id()).isEqualTo("cron-002");
      assertThat(result.get(1).cron()).isEqualTo("0 * * * *");
    }

    @Test
    @DisplayName("empty rows should return an empty collection")
    void emptyRows_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(
          200, "{\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1},\"rows\":[]}");

      List<CronDto> result = cronsClient.list();

      assertThat(result).isEmpty();
    }
  }

  @Nested
  @DisplayName("get - get a single cron trigger")
  class GetTest {

    @Test
    @DisplayName("should GET the tenant-scoped cron by ID")
    void shouldGetCronById() throws Exception {

      httpClient.setResponse(
          200,
          "{\"metadata\":{\"id\":\"cron-001\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowId\":\"wf-001\",\"workflowName\":\"daily-workflow\","
              + "\"cron\":\"0 0 * * *\",\"name\":\"daily-job\",\"enabled\":true}");

      CronDto result = cronsClient.get("cron-001");

      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/" + TENANT_ID + "/workflows/crons/cron-001");
      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("cron-001");
      assertThat(result.name()).isEqualTo("daily-job");
    }

    @Test
    @DisplayName("non-existent ID should throw an exception")
    void nonExistentId_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"cron not found\"}");

      assertThatThrownBy(() -> cronsClient.get("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("delete - delete cron trigger")
  class DeleteTest {

    @Test
    @DisplayName("should DELETE the tenant-scoped cron by ID")
    void shouldDeleteCron() throws Exception {

      httpClient.setResponse(200, "{}");

      boolean result = cronsClient.delete("cron-001");

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("DELETE");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/" + TENANT_ID + "/workflows/crons/cron-001");
      assertThat(result).isTrue();
    }

    @Test
    @DisplayName("deleting a non-existent cron should throw an exception")
    void deleteNonExistent_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"cron not found\"}");

      assertThatThrownBy(() -> cronsClient.delete("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("fail-fast - tenantId must be configured")
  class FailFastTest {

    @Test
    @DisplayName("null tenantId should throw HatchetArgumentException without sending a request")
    void nullTenantId_shouldThrowWithoutRequest() {
      CronsClient client = new DefaultCronsClient(transport, null);
      assertThatThrownBy(() -> client.list()).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("blank tenantId should throw HatchetArgumentException without sending a request")
    void blankTenantId_shouldThrowWithoutRequest() {
      CronsClient client = new DefaultCronsClient(transport, "  ");
      assertThatThrownBy(() -> client.get("cron-001")).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("all CRUD methods should fail fast when tenantId is missing")
    void allMethods_shouldFailFast() {
      CronsClient client = new DefaultCronsClient(transport, null);
      assertThatThrownBy(() -> client.create("wf", new CronCreateOpts("n", "0 0 * * *")))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> client.delete("cron-001"))
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }
  }
}
