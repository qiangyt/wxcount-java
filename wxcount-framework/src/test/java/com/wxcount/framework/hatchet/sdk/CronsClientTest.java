package com.wxcount.framework.hatchet.sdk;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("CronsClient")
class CronsClientTest {

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private CronsClient cronsClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    cronsClient = new DefaultCronsClient(transport);
  }

  @Nested
  @DisplayName("create - 创建 cron 触发器")
  class CreateTest {

    @Test
    @DisplayName("应返回创建的 cron 对象")
    void shouldReturnCreatedCron() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"cron-001\",\"name\":\"daily-job\",\"workflowId\":\"wf-001\",\"cron\":\"0 0 * * *\"}");

      CronCreateOpts opts = new CronCreateOpts("daily-job", "wf-001", "0 0 * * *");
      CronDto result = cronsClient.create(opts);

      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("cron-001");
      assertThat(result.name()).isEqualTo("daily-job");
      assertThat(result.workflowId()).isEqualTo("wf-001");
      assertThat(result.cron()).isEqualTo("0 0 * * *");
    }

    @Test
    @DisplayName("HTTP 4xx 应抛 HatchetRpcException")
    void http4xx_shouldThrowHatchetRpcException() {

      httpClient.setResponse(400, "{\"error\":\"invalid cron expression\"}");

      CronCreateOpts opts = new CronCreateOpts("bad-job", "wf-001", "invalid-cron");
      assertThatThrownBy(() -> cronsClient.create(opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("400");
    }
  }

  @Nested
  @DisplayName("list - 列出所有 cron 触发器")
  class ListTest {

    @Test
    @DisplayName("应返回 cron 列表")
    void shouldReturnCronList() throws Exception {

      httpClient.setResponse(
          200,
          "[{\"id\":\"cron-001\",\"name\":\"daily-job\",\"workflowId\":\"wf-001\",\"cron\":\"0 0 * * *\"},{\"id\":\"cron-002\",\"name\":\"hourly-job\",\"workflowId\":\"wf-001\",\"cron\":\"0 * * * *\"}]");

      List<CronDto> result = cronsClient.list();

      assertThat(result).hasSize(2);
      assertThat(result.get(0).id()).isEqualTo("cron-001");
      assertThat(result.get(1).id()).isEqualTo("cron-002");
    }

    @Test
    @DisplayName("空列表应返回空集合")
    void emptyList_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(200, "[]");

      List<CronDto> result = cronsClient.list();

      assertThat(result).isEmpty();
    }
  }

  @Nested
  @DisplayName("get - 获取单个 cron 触发器")
  class GetTest {

    @Test
    @DisplayName("应返回指定 ID 的 cron 详情")
    void shouldReturnCronDetails() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"cron-001\",\"name\":\"daily-job\",\"workflowId\":\"wf-001\",\"cron\":\"0 0 * * *\"}");

      CronDto result = cronsClient.get("cron-001");

      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("cron-001");
      assertThat(result.name()).isEqualTo("daily-job");
    }

    @Test
    @DisplayName("不存在的 ID 应抛异常")
    void nonExistentId_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"cron not found\"}");

      assertThatThrownBy(() -> cronsClient.get("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("delete - 删除 cron 触发器")
  class DeleteTest {

    @Test
    @DisplayName("应成功删除 cron")
    void shouldDeleteCron() throws Exception {

      httpClient.setResponse(200, "{\"success\":true}");

      boolean result = cronsClient.delete("cron-001");

      assertThat(result).isTrue();
    }

    @Test
    @DisplayName("删除不存在的 cron 应抛异常")
    void deleteNonExistent_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"cron not found\"}");

      assertThatThrownBy(() -> cronsClient.delete("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("CRUD 流程 - 端到端测试")
  class CrudFlowTest {

    @Test
    @DisplayName("完整 CRUD 流程：create → list → get → delete")
    void fullCrudFlow_shouldWorkCorrectly() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"cron-e2e\",\"name\":\"e2e-job\",\"workflowId\":\"wf-001\",\"cron\":\"0 0 * * *\"}");
      CronCreateOpts opts = new CronCreateOpts("e2e-job", "wf-001", "0 0 * * *");
      CronDto created = cronsClient.create(opts);
      assertThat(created).isNotNull();
      assertThat(created.id()).isEqualTo("cron-e2e");

      httpClient.setResponse(
          200,
          "[{\"id\":\"cron-e2e\",\"name\":\"e2e-job\",\"workflowId\":\"wf-001\",\"cron\":\"0 0 * * *\"}]");
      List<CronDto> list = cronsClient.list();
      assertThat(list).anyMatch(c -> c.id().equals("cron-e2e"));

      httpClient.setResponse(
          200,
          "{\"id\":\"cron-e2e\",\"name\":\"e2e-job\",\"workflowId\":\"wf-001\",\"cron\":\"0 0 * * *\"}");
      CronDto fetched = cronsClient.get("cron-e2e");
      assertThat(fetched.id()).isEqualTo("cron-e2e");

      httpClient.setResponse(200, "{\"success\":true}");
      boolean deleted = cronsClient.delete("cron-e2e");
      assertThat(deleted).isTrue();

      httpClient.setResponse(200, "[]");
      List<CronDto> afterDelete = cronsClient.list();
      assertThat(afterDelete).noneMatch(c -> c.id().equals("cron-e2e"));
    }
  }
}
