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

@DisplayName("WebhooksClient")
class WebhooksClientTest {

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private WebhooksClient webhooksClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    webhooksClient = new DefaultWebhooksClient(transport);
  }

  @Nested
  @DisplayName("create - create webhook")
  class CreateTest {

    @Test
    @DisplayName("should return the created webhook object")
    void shouldReturnCreatedWebhook() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"wh-001\",\"name\":\"order-events\",\"url\":\"https://example.com/hooks\",\"workflowIds\":[\"wf-001\",\"wf-002\"]}");

      WebhookCreateOpts opts =
          new WebhookCreateOpts(
              "order-events", "https://example.com/hooks", List.of("wf-001", "wf-002"));
      WebhookDto result = webhooksClient.create(opts);

      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("wh-001");
      assertThat(result.name()).isEqualTo("order-events");
      assertThat(result.url()).isEqualTo("https://example.com/hooks");
      assertThat(result.workflowIds()).containsExactly("wf-001", "wf-002");
    }

    @Test
    @DisplayName("a single workflow ID should create successfully")
    void singleWorkflowId_shouldCreateSuccessfully() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"wh-002\",\"name\":\"payment-events\",\"url\":\"https://payment.com/hook\",\"workflowIds\":[\"wf-003\"]}");

      WebhookCreateOpts opts =
          new WebhookCreateOpts("payment-events", "https://payment.com/hook", List.of("wf-003"));
      WebhookDto result = webhooksClient.create(opts);

      assertThat(result).isNotNull();
      assertThat(result.workflowIds()).hasSize(1);
      assertThat(result.workflowIds().get(0)).isEqualTo("wf-003");
    }

    @Test
    @DisplayName("empty workflow ID list should throw an exception")
    void emptyWorkflowIds_shouldThrowException() {

      httpClient.setResponse(400, "{\"error\":\"at least one workflow_id required\"}");

      WebhookCreateOpts opts =
          new WebhookCreateOpts("invalid-hook", "https://example.com/hook", List.of());
      assertThatThrownBy(() -> webhooksClient.create(opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("400");
    }

    @Test
    @DisplayName("invalid URL should throw an exception")
    void invalidUrl_shouldThrowException() {

      httpClient.setResponse(400, "{\"error\":\"invalid url format\"}");

      WebhookCreateOpts opts =
          new WebhookCreateOpts("bad-url-hook", "not-a-valid-url", List.of("wf-001"));
      assertThatThrownBy(() -> webhooksClient.create(opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("400");
    }

    @Test
    @DisplayName("HTTP 5xx should throw HatchetRpcException")
    void http5xx_shouldThrowHatchetRpcException() {

      httpClient.setResponse(500, "{\"error\":\"internal server error\"}");

      WebhookCreateOpts opts =
          new WebhookCreateOpts("failing-hook", "https://example.com/hook", List.of("wf-001"));
      assertThatThrownBy(() -> webhooksClient.create(opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("500");
    }
  }

  @Nested
  @DisplayName("Create flow - end-to-end test")
  class CreateFlowTest {

    @Test
    @DisplayName("full create flow: verify the completeness of the returned webhook object")
    void fullCreateFlow_shouldReturnCompleteWebhook() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"wh-e2e\",\"name\":\"e2e-webhook\",\"url\":\"https://e2e.example.com/hook\",\"workflowIds\":[\"wf-001\",\"wf-002\"]}");

      WebhookCreateOpts opts =
          new WebhookCreateOpts(
              "e2e-webhook", "https://e2e.example.com/hook", List.of("wf-001", "wf-002"));
      WebhookDto result = webhooksClient.create(opts);

      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("wh-e2e");
      assertThat(result.name()).isEqualTo("e2e-webhook");
      assertThat(result.url()).isEqualTo("https://e2e.example.com/hook");
      assertThat(result.workflowIds()).containsExactly("wf-001", "wf-002");
    }
  }
}
