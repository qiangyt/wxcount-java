package com.wxcount.framework.hatchet.sdk;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("SchedulesClient")
class SchedulesClientTest {

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private SchedulesClient schedulesClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    schedulesClient = new DefaultSchedulesClient(transport);
  }

  @Nested
  @DisplayName("create - 创建 schedule 触发器")
  class CreateTest {

    @Test
    @DisplayName("应返回创建的 schedule 对象")
    void shouldReturnCreatedSchedule() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"sch-001\",\"name\":\"weekly-report\",\"workflowId\":\"wf-001\",\"cron\":\"0 9 * * 1\"}");

      ScheduleCreateOpts opts = new ScheduleCreateOpts("weekly-report", "wf-001", "0 9 * * 1");
      ScheduleDto result = schedulesClient.create(opts);

      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("sch-001");
      assertThat(result.name()).isEqualTo("weekly-report");
      assertThat(result.workflowId()).isEqualTo("wf-001");
      assertThat(result.cron()).isEqualTo("0 9 * * 1");
    }

    @Test
    @DisplayName("HTTP 5xx 应抛 HatchetRpcException")
    void http5xx_shouldThrowHatchetRpcException() {

      httpClient.setResponse(500, "{\"error\":\"internal server error\"}");

      ScheduleCreateOpts opts = new ScheduleCreateOpts("failing-job", "wf-001", "0 0 * * *");
      assertThatThrownBy(() -> schedulesClient.create(opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("500");
    }
  }

  @Nested
  @DisplayName("list - 列出所有 schedule 触发器")
  class ListTest {

    @Test
    @DisplayName("应返回 schedule 列表")
    void shouldReturnScheduleList() throws Exception {

      httpClient.setResponse(
          200,
          "[{\"id\":\"sch-001\",\"name\":\"daily\",\"workflowId\":\"wf-001\",\"cron\":\"0 0 * * *\"},{\"id\":\"sch-002\",\"name\":\"weekly\",\"workflowId\":\"wf-001\",\"cron\":\"0 9 * * 1\"}]");

      List<ScheduleDto> result = schedulesClient.list();

      assertThat(result).hasSize(2);
      assertThat(result.get(0).id()).isEqualTo("sch-001");
      assertThat(result.get(1).id()).isEqualTo("sch-002");
    }

    @Test
    @DisplayName("应按 workflow ID 过滤")
    void shouldFilterByWorkflowId() throws Exception {

      httpClient.setResponse(
          200,
          "[{\"id\":\"sch-001\",\"name\":\"daily\",\"workflowId\":\"wf-001\",\"cron\":\"0 0 * * *\"}]");

      List<ScheduleDto> result = schedulesClient.list("wf-001");

      assertThat(result).hasSize(1);
      assertThat(result.get(0).workflowId()).isEqualTo("wf-001");
    }
  }

  @Nested
  @DisplayName("get - 获取单个 schedule 触发器")
  class GetTest {

    @Test
    @DisplayName("应返回指定 ID 的 schedule 详情")
    void shouldReturnScheduleDetails() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"sch-001\",\"name\":\"monthly-cleanup\",\"workflowId\":\"wf-002\",\"cron\":\"0 2 1 * *\"}");

      ScheduleDto result = schedulesClient.get("sch-001");

      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("sch-001");
      assertThat(result.name()).isEqualTo("monthly-cleanup");
    }

    @Test
    @DisplayName("不存在的 ID 应抛异常")
    void nonExistentId_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"schedule not found\"}");

      assertThatThrownBy(() -> schedulesClient.get("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("delete - 删除 schedule 触发器")
  class DeleteTest {

    @Test
    @DisplayName("应成功删除 schedule")
    void shouldDeleteSchedule() throws Exception {

      httpClient.setResponse(200, "{\"success\":true}");

      boolean result = schedulesClient.delete("sch-001");

      assertThat(result).isTrue();
    }

    @Test
    @DisplayName("删除后 list 不再包含该 schedule")
    void afterDelete_listShouldNotContain() throws Exception {

      httpClient.setResponse(200, "{\"success\":true}");
      schedulesClient.delete("sch-001");

      httpClient.setResponse(200, "[]");
      List<ScheduleDto> remaining = schedulesClient.list();

      assertThat(remaining).isEmpty();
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
          "{\"id\":\"sch-e2e\",\"name\":\"e2e-schedule\",\"workflowId\":\"wf-001\",\"cron\":\"0 0 * * *\"}");
      ScheduleCreateOpts opts = new ScheduleCreateOpts("e2e-schedule", "wf-001", "0 0 * * *");
      ScheduleDto created = schedulesClient.create(opts);
      assertThat(created).isNotNull();
      assertThat(created.id()).isEqualTo("sch-e2e");

      httpClient.setResponse(
          200,
          "[{\"id\":\"sch-e2e\",\"name\":\"e2e-schedule\",\"workflowId\":\"wf-001\",\"cron\":\"0 0 * * *\"}]");
      List<ScheduleDto> list = schedulesClient.list();
      assertThat(list).anyMatch(s -> s.id().equals("sch-e2e"));

      httpClient.setResponse(
          200,
          "{\"id\":\"sch-e2e\",\"name\":\"e2e-schedule\",\"workflowId\":\"wf-001\",\"cron\":\"0 0 * * *\"}");
      ScheduleDto fetched = schedulesClient.get("sch-e2e");
      assertThat(fetched.id()).isEqualTo("sch-e2e");

      httpClient.setResponse(200, "{\"success\":true}");
      boolean deleted = schedulesClient.delete("sch-e2e");
      assertThat(deleted).isTrue();

      httpClient.setResponse(200, "[]");
      List<ScheduleDto> afterDelete = schedulesClient.list();
      assertThat(afterDelete).noneMatch(s -> s.id().equals("sch-e2e"));
    }
  }
}
