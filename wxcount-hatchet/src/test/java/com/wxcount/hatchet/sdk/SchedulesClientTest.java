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
  @DisplayName("create - create schedule trigger")
  class CreateTest {

    @Test
    @DisplayName("should return the created schedule object")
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
    @DisplayName("HTTP 5xx should throw HatchetRpcException")
    void http5xx_shouldThrowHatchetRpcException() {

      httpClient.setResponse(500, "{\"error\":\"internal server error\"}");

      ScheduleCreateOpts opts = new ScheduleCreateOpts("failing-job", "wf-001", "0 0 * * *");
      assertThatThrownBy(() -> schedulesClient.create(opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("500");
    }
  }

  @Nested
  @DisplayName("list - list all schedule triggers")
  class ListTest {

    @Test
    @DisplayName("should return the schedule list")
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
    @DisplayName("should filter by workflow ID")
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
  @DisplayName("get - get a single schedule trigger")
  class GetTest {

    @Test
    @DisplayName("should return the schedule details for the given ID")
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
    @DisplayName("non-existent ID should throw an exception")
    void nonExistentId_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"schedule not found\"}");

      assertThatThrownBy(() -> schedulesClient.get("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("delete - delete schedule trigger")
  class DeleteTest {

    @Test
    @DisplayName("should successfully delete the schedule")
    void shouldDeleteSchedule() throws Exception {

      httpClient.setResponse(200, "{\"success\":true}");

      boolean result = schedulesClient.delete("sch-001");

      assertThat(result).isTrue();
    }

    @Test
    @DisplayName("list after delete should no longer contain that schedule")
    void afterDelete_listShouldNotContain() throws Exception {

      httpClient.setResponse(200, "{\"success\":true}");
      schedulesClient.delete("sch-001");

      httpClient.setResponse(200, "[]");
      List<ScheduleDto> remaining = schedulesClient.list();

      assertThat(remaining).isEmpty();
    }
  }

  @Nested
  @DisplayName("CRUD flow - end-to-end test")
  class CrudFlowTest {

    @Test
    @DisplayName("full CRUD flow: create -> list -> get -> delete")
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
