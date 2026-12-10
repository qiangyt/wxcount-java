package com.wxcount.framework.hatchet.sdk;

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
  @DisplayName("list - 列出所有 workers")
  class ListAllTest {

    @Test
    @DisplayName("应返回所有 workers")
    void shouldReturnAllWorkers() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"metadata\":{\"id\":\"worker-001\"},\"name\":\"worker-1\",\"status\":\"ACTIVE\"},{\"metadata\":{\"id\":\"worker-002\"},\"name\":\"worker-2\",\"status\":\"IDLE\"}],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<WorkerDto> result = workersClient.list();

      assertThat(result).hasSize(2);
      assertThat(result.get(0).id()).isEqualTo("worker-001");
      assertThat(result.get(0).name()).isEqualTo("worker-1");
      assertThat(result.get(0).status()).isEqualTo("ACTIVE");
      assertThat(result.get(1).id()).isEqualTo("worker-002");
    }

    @Test
    @DisplayName("空列表应返回空集合")
    void emptyList_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(
          200, "{\"rows\":[],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<WorkerDto> result = workersClient.list();

      assertThat(result).isEmpty();
    }
  }

  @Nested
  @DisplayName("list - 按 workflow ID 列出 workers")
  class ListByWorkflowIdTest {

    @Test
    @DisplayName("应返回指定 workflow 的 workers")
    void shouldReturnWorkersForWorkflow() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"metadata\":{\"id\":\"worker-001\"},\"name\":\"worker-1\",\"status\":\"ACTIVE\"}],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<WorkerDto> result = workersClient.list("wf-001");

      assertThat(result).hasSize(1);
      assertThat(result.get(0).id()).isEqualTo("worker-001");
    }

    @Test
    @DisplayName("不存在的 workflow 应返回空列表")
    void nonExistentWorkflow_shouldReturnEmptyList() throws Exception {

      httpClient.setResponse(
          200, "{\"rows\":[],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<WorkerDto> result = workersClient.list("nonexistent");

      assertThat(result).isEmpty();
    }
  }

  @Nested
  @DisplayName("get - 获取单个 worker 详情")
  class GetTest {

    @Test
    @DisplayName("应返回指定 ID 的 worker 详情")
    void shouldReturnWorkerDetails() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"worker-001\",\"name\":\"worker-1\",\"workflowId\":\"wf-001\",\"activeTasks\":3,\"status\":\"ACTIVE\",\"lastHeartbeatAt\":1640000000}");

      WorkerDto result = workersClient.get("worker-001");

      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("worker-001");
      assertThat(result.name()).isEqualTo("worker-1");
      assertThat(result.workflowId()).isEqualTo("wf-001");
      assertThat(result.activeTasks()).isEqualTo(3);
      assertThat(result.status()).isEqualTo("ACTIVE");
      assertThat(result.lastHeartbeatAt()).isEqualTo(1640000000L);
    }

    @Test
    @DisplayName("不存在的 ID 应抛异常")
    void nonExistentId_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"worker not found\"}");

      assertThatThrownBy(() -> workersClient.get("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }
}
