/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.LogDto;
import com.wxcount.hatchet.sdk.LogListOpts;
import com.wxcount.hatchet.sdk.LogsClient;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("LogsClient")
class LogsClientTest {

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private LogsClient logsClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    logsClient = new DefaultLogsClient(transport, "test-tenant-id");
  }

  @Nested
  @DisplayName("list - list log lines for the given task")
  class ListByTaskTest {

    @Test
    @DisplayName("should GET the tenant-scoped logs endpoint filtered by taskExternalIds")
    void shouldGetTenantScopedLogsFilteredByTask() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"createdAt\":\"2026-01-01T00:00:00Z\",\"message\":\"task started\","
              + "\"metadata\":{},\"taskExternalId\":\"task-001\","
              + "\"taskDisplayName\":\"step-one\",\"retryCount\":0,\"attempt\":1,"
              + "\"level\":\"INFO\"}],"
              + "\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<LogDto> result = logsClient.list("task-001");

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("GET");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/stable/tenants/test-tenant-id/logs?taskExternalIds=task-001");
      assertThat(result).hasSize(1);
      assertThat(result.get(0).message()).isEqualTo("task started");
      assertThat(result.get(0).taskExternalId()).isEqualTo("task-001");
      assertThat(result.get(0).taskDisplayName()).isEqualTo("step-one");
      assertThat(result.get(0).level()).isEqualTo(LogListOpts.LogLevel.INFO);
      assertThat(result.get(0).attempt()).isEqualTo(1);
    }

    @Test
    @DisplayName("empty list should return an empty collection")
    void emptyList_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(
          200, "{\"rows\":[],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<LogDto> result = logsClient.list("task-001");

      assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("null rows should return an empty collection")
    void nullRows_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(200, "{}");

      List<LogDto> result = logsClient.list("task-001");

      assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("null tenantId should fail fast without sending a request")
    void nullTenantId_shouldThrowWithoutRequest() {
      LogsClient client = new DefaultLogsClient(transport, null);
      assertThatThrownBy(() -> client.list("task-001"))
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("blank tenantId should fail fast without sending a request")
    void blankTenantId_shouldThrowWithoutRequest() {
      LogsClient client = new DefaultLogsClient(transport, " ");
      assertThatThrownBy(() -> client.list("task-001"))
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }
  }

  @Nested
  @DisplayName("list - log lines with filter options")
  class ListWithOptsTest {

    @Test
    @DisplayName("opts fields should map to the v0.105.16 query keys")
    void shouldMapOptsToQueryKeys() throws Exception {

      httpClient.setResponse(
          200, "{\"rows\":[],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<LogDto> result =
          logsClient.list(
              "task-001",
              new LogListOpts(
                  50,
                  "2026-01-01T00:00:00Z",
                  "2026-01-02T00:00:00Z",
                  "error",
                  List.of(LogListOpts.LogLevel.ERROR),
                  LogListOpts.LogOrderByDirection.DESC,
                  2));

      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo(
              "/api/v1/stable/tenants/test-tenant-id/logs"
                  + "?taskExternalIds=task-001&limit=50"
                  + "&since=2026-01-01T00%3A00%3A00Z&until=2026-01-02T00%3A00%3A00Z"
                  + "&search=error&levels=ERROR&order_by_direction=DESC&attempt=2");
      assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("null opts should behave like the plain overload")
    void nullOpts_shouldBehaveLikePlainOverload() throws Exception {

      httpClient.setResponse(
          200, "{\"rows\":[],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<LogDto> result = logsClient.list("task-001", null);

      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/stable/tenants/test-tenant-id/logs?taskExternalIds=task-001");
      assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("multiple levels should repeat the levels query key")
    void multipleLevels_shouldRepeatQueryKey() throws Exception {

      httpClient.setResponse(
          200, "{\"rows\":[],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      logsClient.list(
          null,
          new LogListOpts(
              null,
              null,
              null,
              null,
              List.of(LogListOpts.LogLevel.WARN, LogListOpts.LogLevel.ERROR),
              null,
              null));

      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/stable/tenants/test-tenant-id/logs?levels=WARN&levels=ERROR");
    }
  }
}
