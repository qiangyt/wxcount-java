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

@DisplayName("FiltersClient")
class FiltersClientTest {

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private FiltersClient filtersClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    filtersClient = new DefaultFiltersClient(transport);
  }

  @Nested
  @DisplayName("list - list all filters")
  class ListTest {

    @Test
    @DisplayName("should return the filter list")
    void shouldReturnFilterList() throws Exception {

      httpClient.setResponse(
          200,
          "[{\"id\":\"fil-001\",\"workflowId\":\"wf-001\",\"expression\":\"tenant_id == 'abc'\"},{\"id\":\"fil-002\",\"workflowId\":\"wf-001\",\"expression\":\"priority > 5\"}]");

      List<FilterDto> result = filtersClient.list();

      assertThat(result).hasSize(2);
      assertThat(result.get(0).id()).isEqualTo("fil-001");
      assertThat(result.get(1).id()).isEqualTo("fil-002");
    }

    @Test
    @DisplayName("should filter by workflow ID")
    void shouldFilterByWorkflowId() throws Exception {

      httpClient.setResponse(
          200,
          "[{\"id\":\"fil-001\",\"workflowId\":\"wf-001\",\"expression\":\"tenant_id == 'abc'\"}]");

      List<FilterDto> result = filtersClient.list("wf-001");

      assertThat(result).hasSize(1);
      assertThat(result.get(0).workflowId()).isEqualTo("wf-001");
    }
  }

  @Nested
  @DisplayName("get - get a single filter")
  class GetTest {

    @Test
    @DisplayName("should return the filter details for the given ID")
    void shouldReturnFilterDetails() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"fil-001\",\"workflowId\":\"wf-001\",\"expression\":\"tenant_id == 'abc'\"}");

      FilterDto result = filtersClient.get("fil-001");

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
    @DisplayName("should return the created filter object")
    void shouldReturnCreatedFilter() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"fil-new\",\"workflowId\":\"wf-001\",\"expression\":\"region == 'us-east'\"}");

      FilterCreateOpts opts = new FilterCreateOpts("wf-001", "region == 'us-east'");
      FilterDto result = filtersClient.create(opts);

      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("fil-new");
      assertThat(result.workflowId()).isEqualTo("wf-001");
      assertThat(result.expression()).isEqualTo("region == 'us-east'");
    }

    @Test
    @DisplayName("HTTP 4xx should throw HatchetRpcException")
    void http4xx_shouldThrowHatchetRpcException() {

      httpClient.setResponse(400, "{\"error\":\"invalid expression syntax\"}");

      FilterCreateOpts opts = new FilterCreateOpts("wf-001", "invalid && expression");
      assertThatThrownBy(() -> filtersClient.create(opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("400");
    }
  }

  @Nested
  @DisplayName("delete - delete filter")
  class DeleteTest {

    @Test
    @DisplayName("should successfully delete the filter")
    void shouldDeleteFilter() throws Exception {

      httpClient.setResponse(200, "{\"success\":true}");

      boolean result = filtersClient.delete("fil-001");

      assertThat(result).isTrue();
    }

    @Test
    @DisplayName("get after delete should throw an exception")
    void afterDelete_getShouldThrowException() throws Exception {

      httpClient.setResponse(200, "{\"success\":true}");
      filtersClient.delete("fil-001");

      httpClient.setResponse(404, "{\"error\":\"filter not found\"}");

      assertThatThrownBy(() -> filtersClient.get("fil-001"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("update - update filter")
  class UpdateTest {

    @Test
    @DisplayName("should return the updated filter object")
    void shouldReturnUpdatedFilter() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"fil-001\",\"workflowId\":\"wf-001\",\"expression\":\"updated expression\"}");

      FilterUpdateOpts opts = new FilterUpdateOpts("fil-001", "updated expression");
      FilterDto result = filtersClient.update(opts);

      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("fil-001");
      assertThat(result.expression()).isEqualTo("updated expression");
    }

    @Test
    @DisplayName("updating a non-existent filter should throw an exception")
    void updateNonExistent_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"filter not found\"}");

      FilterUpdateOpts opts = new FilterUpdateOpts("nonexistent", "new expression");
      assertThatThrownBy(() -> filtersClient.update(opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("CRUD flow - end-to-end test")
  class CrudFlowTest {

    @Test
    @DisplayName("full CRUD flow: create -> list -> get -> update -> delete")
    void fullCrudFlow_shouldWorkCorrectly() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"fil-e2e\",\"workflowId\":\"wf-001\",\"expression\":\"tenant_id == 'e2e'\"}");
      FilterCreateOpts createOpts = new FilterCreateOpts("wf-001", "tenant_id == 'e2e'");
      FilterDto created = filtersClient.create(createOpts);
      assertThat(created).isNotNull();
      assertThat(created.id()).isEqualTo("fil-e2e");

      httpClient.setResponse(
          200,
          "[{\"id\":\"fil-e2e\",\"workflowId\":\"wf-001\",\"expression\":\"tenant_id == 'e2e'\"}]");
      List<FilterDto> list = filtersClient.list();
      assertThat(list).anyMatch(f -> f.id().equals("fil-e2e"));

      httpClient.setResponse(
          200,
          "{\"id\":\"fil-e2e\",\"workflowId\":\"wf-001\",\"expression\":\"tenant_id == 'e2e'\"}");
      FilterDto fetched = filtersClient.get("fil-e2e");
      assertThat(fetched.id()).isEqualTo("fil-e2e");

      httpClient.setResponse(
          200,
          "{\"id\":\"fil-e2e\",\"workflowId\":\"wf-001\",\"expression\":\"updated expression\"}");
      FilterUpdateOpts updateOpts = new FilterUpdateOpts("fil-e2e", "updated expression");
      FilterDto updated = filtersClient.update(updateOpts);
      assertThat(updated.expression()).isEqualTo("updated expression");

      httpClient.setResponse(200, "{\"success\":true}");
      boolean deleted = filtersClient.delete("fil-e2e");
      assertThat(deleted).isTrue();

      httpClient.setResponse(200, "[]");
      List<FilterDto> afterDelete = filtersClient.list();
      assertThat(afterDelete).noneMatch(f -> f.id().equals("fil-e2e"));
    }
  }
}
