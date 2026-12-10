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

@DisplayName("LogsClient")
class LogsClientTest {

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private LogsClient logsClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    logsClient = new DefaultLogsClient(transport);
  }

  @Nested
  @DisplayName("list - list audit logs for the given run")
  class ListByRunIdTest {

    @Test
    @DisplayName("should return all audit logs for the given run")
    void shouldReturnAuditLogsForRun() throws Exception {

      httpClient.setResponse(
          200,
          "[{\"id\":\"log-001\",\"runId\":\"run-001\",\"action\":\"CREATE\",\"actor\":\"user-1\",\"message\":\"Run created\",\"createdAt\":1640000000},{\"id\":\"log-002\",\"runId\":\"run-001\",\"action\":\"START\",\"actor\":\"system\",\"message\":\"Run started\",\"createdAt\":1640000001}]");

      List<LogDto> result = logsClient.list("run-001");

      assertThat(result).hasSize(2);
      assertThat(result.get(0).id()).isEqualTo("log-001");
      assertThat(result.get(0).runId()).isEqualTo("run-001");
      assertThat(result.get(0).action()).isEqualTo("CREATE");
      assertThat(result.get(0).actor()).isEqualTo("user-1");
      assertThat(result.get(0).message()).isEqualTo("Run created");
      assertThat(result.get(1).action()).isEqualTo("START");
    }

    @Test
    @DisplayName("empty list should return an empty collection")
    void emptyList_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(200, "[]");

      List<LogDto> result = logsClient.list("run-001");

      assertThat(result).isEmpty();
    }
  }

  @Nested
  @DisplayName("list - audit logs with filter conditions")
  class ListWithFiltersTest {

    @Test
    @DisplayName("filtering by action should return matching logs")
    void shouldFilterByAction() throws Exception {

      httpClient.setResponse(
          200,
          "[{\"id\":\"log-001\",\"runId\":\"run-001\",\"action\":\"CREATE\",\"actor\":\"user-1\",\"message\":\"Run created\",\"createdAt\":1640000000}]");

      List<LogDto> result = logsClient.list("run-001", "CREATE", null);

      assertThat(result).hasSize(1);
      assertThat(result.get(0).action()).isEqualTo("CREATE");
    }

    @Test
    @DisplayName("filtering by actor should return matching logs")
    void shouldFilterByActor() throws Exception {

      httpClient.setResponse(
          200,
          "[{\"id\":\"log-001\",\"runId\":\"run-001\",\"action\":\"CREATE\",\"actor\":\"admin\",\"message\":\"Run created\",\"createdAt\":1640000000}]");

      List<LogDto> result = logsClient.list("run-001", null, "admin");

      assertThat(result).hasSize(1);
      assertThat(result.get(0).actor()).isEqualTo("admin");
    }

    @Test
    @DisplayName("non-existent run ID should return an empty list")
    void nonExistentRunId_shouldReturnEmptyList() throws Exception {

      httpClient.setResponse(200, "[]");

      List<LogDto> result = logsClient.list("nonexistent");

      assertThat(result).isEmpty();
    }
  }
}
