/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.CelClient;
import com.wxcount.hatchet.sdk.CelDebugRequestOpts;
import com.wxcount.hatchet.sdk.CelDebugResultDto;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("CelClient")
class CelClientTest {

  private static final String TENANT_ID = "test-tenant-id";

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private CelClient celClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    celClient = new DefaultCelClient(transport, TENANT_ID);
  }

  @Nested
  @DisplayName("debug - debug CEL expression")
  class DebugTest {

    @Test
    @DisplayName("should POST to the tenant-scoped cel debug endpoint")
    void shouldPostToTenantScopedEndpoint() throws Exception {

      httpClient.setResponse(200, "{\"status\":\"success\",\"output\":true}");

      CelDebugRequestOpts opts =
          new CelDebugRequestOpts("input.age > 18", Map.of("age", 42), Map.of(), Map.of("k", "v"));
      CelDebugResultDto result = celClient.debug(opts);

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("POST");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/stable/tenants/" + TENANT_ID + "/cel/debug");
      assertThat(result.status()).isEqualTo("success");
      assertThat(result.output()).isTrue();
      assertThat(result.error()).isNull();
    }

    @Test
    @DisplayName("error evaluation should return status=error with message")
    void errorEvaluation_shouldReturnErrorStatus() throws Exception {

      httpClient.setResponse(200, "{\"status\":\"error\",\"error\":\"invalid expression syntax\"}");

      CelDebugRequestOpts opts =
          new CelDebugRequestOpts("invalid.syntax", Map.of(), Map.of(), Map.of());
      CelDebugResultDto result = celClient.debug(opts);

      assertThat(result.status()).isEqualTo("error");
      assertThat(result.error()).isEqualTo("invalid expression syntax");
      assertThat(result.output()).isNull();
    }

    @Test
    @DisplayName("expression with filter payload and metadata should evaluate")
    void expressionWithPayloadAndMetadata_shouldEvaluate() throws Exception {

      httpClient.setResponse(200, "{\"status\":\"success\",\"output\":true}");

      CelDebugRequestOpts opts =
          new CelDebugRequestOpts(
              "input.tenant == metadata.tenant && payload.enabled",
              Map.of("tenant", "tenant-001"),
              Map.of("enabled", true),
              Map.of("tenant", "tenant-001"));
      CelDebugResultDto result = celClient.debug(opts);

      assertThat(result.status()).isEqualTo("success");
      assertThat(result.output()).isTrue();
    }

    @Test
    @DisplayName("HTTP 4xx should throw HatchetRpcException")
    void http4xx_shouldThrowHatchetRpcException() {

      httpClient.setResponse(400, "{\"error\":\"invalid expression\"}");

      CelDebugRequestOpts opts = new CelDebugRequestOpts("invalid", Map.of(), Map.of(), Map.of());
      assertThatThrownBy(() -> celClient.debug(opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("400");
    }
  }

  @Nested
  @DisplayName("fail-fast - tenantId must be configured")
  class FailFastTest {

    @Test
    @DisplayName("null tenantId should throw HatchetArgumentException without sending a request")
    void nullTenantId_shouldThrowWithoutRequest() {
      CelClient client = new DefaultCelClient(transport, null);
      assertThatThrownBy(
              () -> client.debug(new CelDebugRequestOpts("e", Map.of(), Map.of(), Map.of())))
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("blank tenantId should throw HatchetArgumentException without sending a request")
    void blankTenantId_shouldThrowWithoutRequest() {
      CelClient client = new DefaultCelClient(transport, "");
      assertThatThrownBy(
              () -> client.debug(new CelDebugRequestOpts("e", Map.of(), Map.of(), Map.of())))
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }
  }
}
