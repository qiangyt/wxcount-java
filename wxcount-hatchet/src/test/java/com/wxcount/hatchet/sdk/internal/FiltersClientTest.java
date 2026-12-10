/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.FilterCreateOpts;
import com.wxcount.hatchet.sdk.FilterDto;
import com.wxcount.hatchet.sdk.FilterUpdateOpts;
import com.wxcount.hatchet.sdk.FiltersClient;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("FiltersClient")
class FiltersClientTest {

  private static final String TENANT_ID = "test-tenant-id";

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private FiltersClient filtersClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    filtersClient = new DefaultFiltersClient(transport, TENANT_ID);
  }

  @Nested
  @DisplayName("list - list filters")
  class ListTest {

    @Test
    @DisplayName("should GET the tenant-scoped filters endpoint and unwrap rows")
    void shouldGetTenantScopedEndpointAndUnwrapRows() throws Exception {

      httpClient.setResponse(
          200,
          "{\"pagination\":{\"current_page\":0,\"next_page\":1,\"num_pages\":1},"
              + "\"rows\":["
              + "{\"metadata\":{\"id\":\"fil-001\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowId\":\"wf-001\",\"scope\":\"default\","
              + "\"expression\":\"tenant_id == 'abc'\",\"payload\":{},\"isDeclarative\":true},"
              + "{\"metadata\":{\"id\":\"fil-002\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowId\":\"wf-001\",\"scope\":\"default\","
              + "\"expression\":\"priority > 5\",\"payload\":{},\"isDeclarative\":true}]}");

      List<FilterDto> result = filtersClient.list();

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("GET");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/stable/tenants/" + TENANT_ID + "/filters");
      assertThat(result).hasSize(2);
      assertThat(result.get(0).id()).isEqualTo("fil-001");
      assertThat(result.get(0).expression()).isEqualTo("tenant_id == 'abc'");
      assertThat(result.get(0).scope()).isEqualTo("default");
      assertThat(result.get(1).id()).isEqualTo("fil-002");
    }

    @Test
    @DisplayName("should filter by workflowIds query parameter")
    void shouldFilterByWorkflowIds() throws Exception {

      httpClient.setResponse(
          200,
          "{\"pagination\":{\"current_page\":0,\"next_page\":1,\"num_pages\":1},"
              + "\"rows\":[{\"metadata\":{\"id\":\"fil-001\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowId\":\"wf-001\",\"scope\":\"default\","
              + "\"expression\":\"tenant_id == 'abc'\",\"payload\":{}}]}");

      List<FilterDto> result = filtersClient.list("wf-001");

      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/stable/tenants/" + TENANT_ID + "/filters?workflowIds=wf-001");
      assertThat(result).hasSize(1);
      assertThat(result.get(0).workflowId()).isEqualTo("wf-001");
    }
  }

  @Nested
  @DisplayName("get - get a single filter")
  class GetTest {

    @Test
    @DisplayName("should GET the tenant-scoped filter by ID")
    void shouldGetFilterById() throws Exception {

      httpClient.setResponse(
          200,
          "{\"metadata\":{\"id\":\"fil-001\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowId\":\"wf-001\",\"scope\":\"default\","
              + "\"expression\":\"tenant_id == 'abc'\",\"payload\":{}}");

      FilterDto result = filtersClient.get("fil-001");

      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/stable/tenants/" + TENANT_ID + "/filters/fil-001");
      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("fil-001");
      assertThat(result.expression()).isEqualTo("tenant_id == 'abc'");
    }

    @Test
    @DisplayName("non-existent ID should throw an exception")
    void nonExistentId_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"filter not found\"}");

      assertThatThrownBy(() -> filtersClient.get("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("create - create filter")
  class CreateTest {

    @Test
    @DisplayName("should POST to the tenant-scoped filters endpoint")
    void shouldPostToTenantScopedEndpoint() throws Exception {

      httpClient.setResponse(
          200,
          "{\"metadata\":{\"id\":\"fil-new\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowId\":\"wf-001\",\"scope\":\"default\","
              + "\"expression\":\"region == 'us-east'\",\"payload\":{}}");

      FilterCreateOpts opts = new FilterCreateOpts("wf-001", "region == 'us-east'", "default");
      FilterDto result = filtersClient.create(opts);

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("POST");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/stable/tenants/" + TENANT_ID + "/filters");
      assertThat(result.id()).isEqualTo("fil-new");
      assertThat(result.workflowId()).isEqualTo("wf-001");
      assertThat(result.expression()).isEqualTo("region == 'us-east'");
    }

    @Test
    @DisplayName("HTTP 4xx should throw HatchetRpcException")
    void http4xx_shouldThrowHatchetRpcException() {

      httpClient.setResponse(400, "{\"error\":\"invalid expression syntax\"}");

      FilterCreateOpts opts = new FilterCreateOpts("wf-001", "invalid && expression", "default");
      assertThatThrownBy(() -> filtersClient.create(opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("400");
    }
  }

  @Nested
  @DisplayName("update - update filter")
  class UpdateTest {

    @Test
    @DisplayName("should PATCH the tenant-scoped filter by ID")
    void shouldPatchFilterById() throws Exception {

      httpClient.setResponse(
          200,
          "{\"metadata\":{\"id\":\"fil-001\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"workflowId\":\"wf-001\",\"scope\":\"default\","
              + "\"expression\":\"updated expression\",\"payload\":{}}");

      FilterDto result =
          filtersClient.update(
              "fil-001", new FilterUpdateOpts("updated expression", null, Map.of()));

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("PATCH");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/stable/tenants/" + TENANT_ID + "/filters/fil-001");
      assertThat(result.expression()).isEqualTo("updated expression");
    }

    @Test
    @DisplayName("updating a non-existent filter should throw an exception")
    void updateNonExistent_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"filter not found\"}");

      assertThatThrownBy(
              () -> filtersClient.update("nonexistent", new FilterUpdateOpts("e", null, Map.of())))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("delete - delete filter")
  class DeleteTest {

    @Test
    @DisplayName("should DELETE the tenant-scoped filter by ID")
    void shouldDeleteFilterById() throws Exception {

      httpClient.setResponse(200, "{}");

      boolean result = filtersClient.delete("fil-001");

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("DELETE");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/stable/tenants/" + TENANT_ID + "/filters/fil-001");
      assertThat(result).isTrue();
    }
  }

  @Nested
  @DisplayName("fail-fast - tenantId must be configured")
  class FailFastTest {

    @Test
    @DisplayName("null tenantId should throw HatchetArgumentException without sending a request")
    void nullTenantId_shouldThrowWithoutRequest() {
      FiltersClient client = new DefaultFiltersClient(transport, null);
      assertThatThrownBy(() -> client.list()).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("blank tenantId should throw HatchetArgumentException without sending a request")
    void blankTenantId_shouldThrowWithoutRequest() {
      FiltersClient client = new DefaultFiltersClient(transport, "\t");
      assertThatThrownBy(() -> client.get("fil-001")).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("all methods should fail fast when tenantId is missing")
    void allMethods_shouldFailFast() {
      FiltersClient client = new DefaultFiltersClient(transport, null);
      assertThatThrownBy(() -> client.create(new FilterCreateOpts("wf", "e", "s")))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> client.update("fil-001", new FilterUpdateOpts("e", "s", Map.of())))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> client.delete("fil-001"))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> client.list("wf-001")).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }
  }
}
