package com.wxcount.framework.hatchet.sdk;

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
    workflowsClient = new DefaultWorkflowsClient(transport);
  }

  @Nested
  @DisplayName("list - 列出所有 workflows")
  class ListTest {

    @Test
    @DisplayName("应返回所有 workflows")
    void shouldReturnAllWorkflows() throws Exception {

      httpClient.setResponse(
          200,
          "[{\"id\":\"wf-001\",\"name\":\"workflow-1\",\"version\":\"1.0\",\"isActive\":true},{\"id\":\"wf-002\",\"name\":\"workflow-2\",\"version\":\"2.0\",\"isActive\":false}]");

      List<WorkflowDto> result = workflowsClient.list();

      assertThat(result).hasSize(2);
      assertThat(result.get(0).id()).isEqualTo("wf-001");
      assertThat(result.get(0).name()).isEqualTo("workflow-1");
      assertThat(result.get(0).version()).isEqualTo("1.0");
      assertThat(result.get(0).isActive()).isTrue();
      assertThat(result.get(1).id()).isEqualTo("wf-002");
      assertThat(result.get(1).isActive()).isFalse();
    }

    @Test
    @DisplayName("空列表应返回空集合")
    void emptyList_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(200, "[]");

      List<WorkflowDto> result = workflowsClient.list();

      assertThat(result).isEmpty();
    }
  }

  @Nested
  @DisplayName("get - 获取单个 workflow 详情")
  class GetTest {

    @Test
    @DisplayName("应返回指定 ID 的 workflow 详情")
    void shouldReturnWorkflowDetails() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"wf-001\",\"name\":\"workflow-1\",\"version\":\"1.0\",\"createdAt\":1640000000,\"updatedAt\":1640000001,\"isActive\":true}");

      WorkflowDto result = workflowsClient.get("wf-001");

      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("wf-001");
      assertThat(result.name()).isEqualTo("workflow-1");
      assertThat(result.version()).isEqualTo("1.0");
      assertThat(result.createdAt()).isEqualTo(1640000000L);
      assertThat(result.updatedAt()).isEqualTo(1640000001L);
      assertThat(result.isActive()).isTrue();
    }

    @Test
    @DisplayName("不存在的 ID 应抛异常")
    void nonExistentId_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"workflow not found\"}");

      assertThatThrownBy(() -> workflowsClient.get("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }
}
