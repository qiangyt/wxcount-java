package com.wxcount.framework.hatchet.sdk;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("RunsClient")
class RunsClientTest {

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private RunsClient runsClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    runsClient = new DefaultRunsClient(transport);
  }

  @Nested
  @DisplayName("get - 获取 run 详情")
  class GetTest {

    @Test
    @DisplayName("应返回指定 ID 的 run 详情")
    void shouldReturnRunDetails() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"run-001\",\"workflowId\":\"wf-001\",\"status\":\"COMPLETED\",\"input\":\"{\\\"key\\\":\\\"value\\\"}\"}");

      RunDto result = runsClient.get("run-001");

      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("run-001");
      assertThat(result.workflowId()).isEqualTo("wf-001");
      assertThat(result.status()).isEqualTo(HatchetRunStatus.COMPLETED);
    }

    @Test
    @DisplayName("不存在的 ID 应抛异常")
    void nonExistentId_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"run not found\"}");

      assertThatThrownBy(() -> runsClient.get("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("getStatus - 获取 run 状态")
  class GetStatusTest {

    @Test
    @DisplayName("应返回 QUEUED 状态")
    void shouldReturnQueuedStatus() throws Exception {

      httpClient.setResponse(200, "{\"id\":\"run-001\",\"status\":\"QUEUED\"}");

      HatchetRunStatus status = runsClient.getStatus("run-001");

      assertThat(status).isEqualTo(HatchetRunStatus.QUEUED);
    }

    @Test
    @DisplayName("应返回 RUNNING 状态")
    void shouldReturnRunningStatus() throws Exception {

      httpClient.setResponse(200, "{\"id\":\"run-001\",\"status\":\"RUNNING\"}");

      HatchetRunStatus status = runsClient.getStatus("run-001");

      assertThat(status).isEqualTo(HatchetRunStatus.RUNNING);
    }

    @Test
    @DisplayName("应返回 COMPLETED 状态")
    void shouldReturnCompletedStatus() throws Exception {

      httpClient.setResponse(200, "{\"id\":\"run-001\",\"status\":\"COMPLETED\"}");

      HatchetRunStatus status = runsClient.getStatus("run-001");

      assertThat(status).isEqualTo(HatchetRunStatus.COMPLETED);
    }

    @Test
    @DisplayName("应返回 FAILED 状态")
    void shouldReturnFailedStatus() throws Exception {

      httpClient.setResponse(200, "{\"id\":\"run-001\",\"status\":\"FAILED\"}");

      HatchetRunStatus status = runsClient.getStatus("run-001");

      assertThat(status).isEqualTo(HatchetRunStatus.FAILED);
    }

    @Test
    @DisplayName("应返回 CANCELLED 状态")
    void shouldReturnCancelledStatus() throws Exception {

      httpClient.setResponse(200, "{\"id\":\"run-001\",\"status\":\"CANCELLED\"}");

      HatchetRunStatus status = runsClient.getStatus("run-001");

      assertThat(status).isEqualTo(HatchetRunStatus.CANCELLED);
    }
  }

  @Nested
  @DisplayName("restore - 恢复被驱逐的 durable task")
  class RestoreTest {

    @Test
    @DisplayName("应 POST /api/v1/stable/tasks/{id}/restore 并返回 requeued")
    void shouldRestoreEvictedTaskAndReturnRequeued() throws Exception {

      httpClient.setResponse(200, "{\"requeued\":true}");

      RestoreTaskResult result = runsClient.restore("task-external-001");

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("POST");
      assertThat(httpClient.getLastRequest().getUri().toString())
          .isEqualTo("http://localhost:8080/api/v1/stable/tasks/task-external-001/restore");
      assertThat(result.requeued()).isTrue();
    }

    @Test
    @DisplayName("engine 未重排时返回 requeued=false")
    void shouldReturnRequeuedFalseWhenNotRequeued() throws Exception {

      httpClient.setResponse(200, "{\"requeued\":false}");

      RestoreTaskResult result = runsClient.restore("task-external-001");

      assertThat(result.requeued()).isFalse();
    }
  }

  @Nested
  @DisplayName("list - 列出 runs")
  class ListTest {

    @BeforeEach
    void setUpList() {

      runsClient = new DefaultRunsClient(transport, "test-tenant-id");
    }

    @Test
    @DisplayName("应返回所有 runs")
    void shouldReturnAllRuns() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"metadata\":{\"id\":\"run-001\"},\"status\":\"COMPLETED\"},{\"metadata\":{\"id\":\"run-002\"},\"status\":\"RUNNING\"}],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RunDto> result = runsClient.list(null, null);

      assertThat(result).hasSize(2);
      assertThat(result.get(0).id()).isEqualTo("run-001");
      assertThat(result.get(1).id()).isEqualTo("run-002");
    }

    @Test
    @DisplayName("按 workflow ID 过滤应返回相关 runs")
    void shouldFilterByWorkflowId() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"metadata\":{\"id\":\"run-001\"},\"status\":\"COMPLETED\",\"workflowId\":\"wf-001\"}],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RunDto> result = runsClient.list("wf-001", null);

      assertThat(result).hasSize(1);
      assertThat(result.get(0).workflowId()).isEqualTo("wf-001");
    }

    @Test
    @DisplayName("按 status 过滤应返回匹配 runs")
    void shouldFilterByStatus() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"metadata\":{\"id\":\"run-001\"},\"status\":\"COMPLETED\"}],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RunDto> result = runsClient.list(null, HatchetRunStatus.COMPLETED);

      assertThat(result).hasSize(1);
      assertThat(result.get(0).status()).isEqualTo(HatchetRunStatus.COMPLETED);
    }

    @Test
    @DisplayName("空列表应返回空集合")
    void emptyList_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(
          200, "{\"rows\":[],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RunDto> result = runsClient.list(null, null);

      assertThat(result).isEmpty();
    }
  }

  @Nested
  @DisplayName("subscribeToStream - 订阅流事件")
  class SubscribeToStreamTest {

    @Test
    @DisplayName("gRPC streaming 未实现时应抛 HatchetStateException")
    void grpcNotImplemented_shouldThrowHatchetStateException() {

      assertThatThrownBy(() -> runsClient.subscribeToStream("run-001"))
          .isInstanceOf(HatchetStateException.class)
          .hasMessageContaining("gRPC streaming");
    }
  }

  @Nested
  @DisplayName("branchDurableTask - 分支 durable task（tenantId 未配置时 fail-fast）")
  class BranchDurableTaskTest {

    @Test
    @DisplayName("未注入 tenantId 时应抛 HatchetArgumentException（tenant-scoped 端点无法拼 path）")
    void tenantIdNotConfigured_shouldThrowHatchetArgumentException() {

      assertThatThrownBy(() -> runsClient.branchDurableTask("task-external-001", 10L, 1L))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("tenantId");
    }
  }
}
