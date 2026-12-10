/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("CelClient")
class CelClientTest {

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private CelClient celClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    celClient = new DefaultCelClient(transport);
  }

  @Nested
  @DisplayName("debug - debug CEL expression")
  class DebugTest {

    @Test
    @DisplayName("should successfully evaluate a valid CEL expression")
    void shouldEvaluateValidExpression() throws Exception {

      httpClient.setResponse(
          200, "{\"success\":true,\"value\":\"42\",\"evaluatedExpression\":\"input.age > 18\"}");

      CelDebugResultDto result = celClient.debug("input.age > 18", "{\"age\":42}");

      assertThat(result).isNotNull();
      assertThat(result.success()).isTrue();
      assertThat(result.value()).isEqualTo("42");
      assertThat(result.errorMessage()).isNull();
      assertThat(result.evaluatedExpression()).isEqualTo("input.age > 18");
    }

    @Test
    @DisplayName("invalid expression should return success=false")
    void invalidExpression_shouldReturnFalseSuccess() throws Exception {

      httpClient.setResponse(
          200,
          "{\"success\":false,\"value\":null,\"errorMessage\":\"invalid expression syntax\",\"evaluatedExpression\":\"invalid.syntax\"}");

      CelDebugResultDto result = celClient.debug("invalid.syntax", null);

      assertThat(result.success()).isFalse();
      assertThat(result.errorMessage()).isEqualTo("invalid expression syntax");
    }

    @Test
    @DisplayName("expression with metadata should evaluate correctly")
    void expressionWithMetadata_shouldEvaluateCorrectly() throws Exception {

      httpClient.setResponse(
          200,
          "{\"success\":true,\"value\":\"tenant-001\",\"evaluatedExpression\":\"input.tenant == metadata.tenant\"}");

      CelDebugResultDto result =
          celClient.debug(
              "input.tenant == metadata.tenant",
              "{\"tenant\":\"tenant-001\"}",
              "{\"tenant\":\"tenant-001\"}",
              null);

      assertThat(result.success()).isTrue();
      assertThat(result.value()).isEqualTo("tenant-001");
    }

    @Test
    @DisplayName("expression with payload should evaluate correctly")
    void expressionWithPayload_shouldEvaluateCorrectly() throws Exception {

      httpClient.setResponse(
          200,
          "{\"success\":true,\"value\":\"true\",\"evaluatedExpression\":\"payload.enabled == true\"}");

      CelDebugResultDto result =
          celClient.debug("payload.enabled == true", null, null, "{\"enabled\":true}");

      assertThat(result.success()).isTrue();
      assertThat(result.value()).isEqualTo("true");
    }

    @Test
    @DisplayName("HTTP 4xx should throw HatchetRpcException")
    void http4xx_shouldThrowHatchetRpcException() {

      httpClient.setResponse(400, "{\"error\":\"invalid expression\"}");

      assertThatThrownBy(() -> celClient.debug("invalid", null))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("400");
    }
  }

  @Nested
  @DisplayName("debug - simplified method")
  class DebugSimplifiedTest {

    @Test
    @DisplayName("two-arg version should call the four-arg version")
    void twoParamVersion_shouldCallFourParamVersion() throws Exception {

      httpClient.setResponse(
          200, "{\"success\":true,\"value\":\"true\",\"evaluatedExpression\":\"input.active\"}");

      CelDebugResultDto result = celClient.debug("input.active", "{\"active\":true}");

      assertThat(result.success()).isTrue();
      assertThat(result.value()).isEqualTo("true");
    }
  }
}
