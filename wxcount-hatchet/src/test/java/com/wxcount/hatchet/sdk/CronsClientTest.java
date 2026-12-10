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
  @DisplayName("create - create cron trigger")
  class CreateTest {

    @Test
    @DisplayName("should return the created cron object")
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
    @DisplayName("HTTP 4xx should throw HatchetRpcException")
    void http4xx_shouldThrowHatchetRpcException() {

      httpClient.setResponse(400, "{\"error\":\"invalid cron expression\"}");

      CronCreateOpts opts = new CronCreateOpts("bad-job", "wf-001", "invalid-cron");
      assertThatThrownBy(() -> cronsClient.create(opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("400");
    }
  }

  @Nested
  @DisplayName("list - list all cron triggers")
  class ListTest {

    @Test
    @DisplayName("should return the cron list")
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
    @DisplayName("empty list should return an empty collection")
    void emptyList_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(200, "[]");

      List<CronDto> result = cronsClient.list();

      assertThat(result).isEmpty();
    }
  }

  @Nested
  @DisplayName("get - get a single cron trigger")
  class GetTest {

    @Test
    @DisplayName("should return the cron details for the given ID")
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
    @DisplayName("should successfully delete the cron")
    void shouldDeleteCron() throws Exception {

      httpClient.setResponse(200, "{\"success\":true}");

      boolean result = cronsClient.delete("cron-001");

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
  @DisplayName("CRUD flow - end-to-end test")
  class CrudFlowTest {

    @Test
    @DisplayName("full CRUD flow: create -> list -> get -> delete")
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
