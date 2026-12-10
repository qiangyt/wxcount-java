package com.wxcount.framework.hatchet.sdk;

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
  @DisplayName("list - 列出所有 filters")
  class ListTest {

    @Test
    @DisplayName("应返回 filter 列表")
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
    @DisplayName("应按 workflow ID 过滤")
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
  @DisplayName("get - 获取单个 filter")
  class GetTest {

    @Test
    @DisplayName("应返回指定 ID 的 filter 详情")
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
    @DisplayName("不存在的 ID 应抛异常")
    void nonExistentId_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"filter not found\"}");

      assertThatThrownBy(() -> filtersClient.get("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("create - 创建 filter")
  class CreateTest {

    @Test
    @DisplayName("应返回创建的 filter 对象")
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
    @DisplayName("HTTP 4xx 应抛 HatchetRpcException")
    void http4xx_shouldThrowHatchetRpcException() {

      httpClient.setResponse(400, "{\"error\":\"invalid expression syntax\"}");

      FilterCreateOpts opts = new FilterCreateOpts("wf-001", "invalid && expression");
      assertThatThrownBy(() -> filtersClient.create(opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("400");
    }
  }

  @Nested
  @DisplayName("delete - 删除 filter")
  class DeleteTest {

    @Test
    @DisplayName("应成功删除 filter")
    void shouldDeleteFilter() throws Exception {

      httpClient.setResponse(200, "{\"success\":true}");

      boolean result = filtersClient.delete("fil-001");

      assertThat(result).isTrue();
    }

    @Test
    @DisplayName("删除后 get 应抛异常")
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
  @DisplayName("update - 更新 filter")
  class UpdateTest {

    @Test
    @DisplayName("应返回更新后的 filter 对象")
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
    @DisplayName("更新不存在的 filter 应抛异常")
    void updateNonExistent_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"filter not found\"}");

      FilterUpdateOpts opts = new FilterUpdateOpts("nonexistent", "new expression");
      assertThatThrownBy(() -> filtersClient.update(opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("CRUD 流程 - 端到端测试")
  class CrudFlowTest {

    @Test
    @DisplayName("完整 CRUD 流程：create → list → get → update → delete")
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
