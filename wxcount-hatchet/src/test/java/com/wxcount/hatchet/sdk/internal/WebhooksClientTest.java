/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import com.wxcount.hatchet.sdk.WebhookCreateOpts;
import com.wxcount.hatchet.sdk.WebhookDto;
import com.wxcount.hatchet.sdk.WebhookUpdateOpts;
import com.wxcount.hatchet.sdk.WebhooksClient;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("WebhooksClient")
class WebhooksClientTest {

  private static final String TENANT_ID = "test-tenant-id";

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private WebhooksClient webhooksClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    webhooksClient = new DefaultWebhooksClient(transport, TENANT_ID);
  }

  @Nested
  @DisplayName("list - list webhooks")
  class ListTest {

    @Test
    @DisplayName("should GET the tenant-scoped webhooks endpoint and unwrap rows")
    void shouldGetTenantScopedEndpointAndUnwrapRows() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":["
              + "{\"metadata\":{\"id\":\"wh-001\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"name\":\"github-push\","
              + "\"sourceName\":\"github\",\"eventKeyExpression\":\"body.after\","
              + "\"authType\":\"HMAC\"},"
              + "{\"metadata\":{\"id\":\"wh-002\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"name\":\"stripe-payment\","
              + "\"sourceName\":\"stripe\",\"eventKeyExpression\":\"body.id\","
              + "\"authType\":\"BASIC\"}]}");

      List<WebhookDto> result = webhooksClient.list();

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("GET");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/stable/tenants/" + TENANT_ID + "/webhooks");
      assertThat(result).hasSize(2);
      assertThat(result.get(0).id()).isEqualTo("wh-001");
      assertThat(result.get(0).name()).isEqualTo("github-push");
      assertThat(result.get(0).sourceName()).isEqualTo("github");
      assertThat(result.get(0).eventKeyExpression()).isEqualTo("body.after");
      assertThat(result.get(1).id()).isEqualTo("wh-002");
    }

    @Test
    @DisplayName("empty rows should return an empty collection")
    void emptyRows_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(200, "{\"rows\":[]}");

      List<WebhookDto> result = webhooksClient.list();

      assertThat(result).isEmpty();
    }
  }

  @Nested
  @DisplayName("create - create webhook")
  class CreateTest {

    @Test
    @DisplayName("should POST to the tenant-scoped webhooks endpoint")
    void shouldPostToTenantScopedEndpoint() throws Exception {

      httpClient.setResponse(
          200,
          "{\"metadata\":{\"id\":\"wh-001\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"name\":\"github-push\",\"sourceName\":\"github\","
              + "\"eventKeyExpression\":\"body.after\",\"scopeExpression\":\"body.repo == 'r'\","
              + "\"authType\":\"HMAC\"}");

      WebhookCreateOpts opts =
          WebhookCreateOpts.hmac(
              "github-push", "github", "body.after", "sha256", "hex", "X-Signature", "secret");
      WebhookDto result = webhooksClient.create(opts);

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("POST");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/stable/tenants/" + TENANT_ID + "/webhooks");
      assertThat(result.id()).isEqualTo("wh-001");
      assertThat(result.name()).isEqualTo("github-push");
      assertThat(result.authType()).isEqualTo("HMAC");
    }

    @Test
    @DisplayName("basic auth create should succeed")
    void basicAuthCreate_shouldSucceed() throws Exception {

      httpClient.setResponse(
          200,
          "{\"metadata\":{\"id\":\"wh-002\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"name\":\"stripe-payment\",\"sourceName\":\"stripe\","
              + "\"eventKeyExpression\":\"body.id\",\"authType\":\"BASIC\"}");

      WebhookCreateOpts opts =
          WebhookCreateOpts.basic("stripe-payment", "stripe", "body.id", "user", "pass");
      WebhookDto result = webhooksClient.create(opts);

      assertThat(result.authType()).isEqualTo("BASIC");
    }

    @Test
    @DisplayName("HTTP 4xx should throw HatchetRpcException")
    void http4xx_shouldThrowHatchetRpcException() {

      httpClient.setResponse(400, "{\"error\":\"invalid auth\"}");

      WebhookCreateOpts opts =
          WebhookCreateOpts.apiKey("bad-hook", "github", "body.after", "X-Key", "k");
      assertThatThrownBy(() -> webhooksClient.create(opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("400");
    }
  }

  @Nested
  @DisplayName("get - get a webhook by name")
  class GetTest {

    @Test
    @DisplayName("should GET the tenant-scoped webhook by name")
    void shouldGetWebhookByName() throws Exception {

      httpClient.setResponse(
          200,
          "{\"metadata\":{\"id\":\"wh-001\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"name\":\"github-push\",\"sourceName\":\"github\","
              + "\"eventKeyExpression\":\"body.after\",\"authType\":\"HMAC\"}");

      WebhookDto result = webhooksClient.get("github-push");

      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/stable/tenants/" + TENANT_ID + "/webhooks/github-push");
      assertThat(result.id()).isEqualTo("wh-001");
    }

    @Test
    @DisplayName("non-existent name should throw an exception")
    void nonExistentName_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"webhook not found\"}");

      assertThatThrownBy(() -> webhooksClient.get("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }
  }

  @Nested
  @DisplayName("update - update a webhook by name")
  class UpdateTest {

    @Test
    @DisplayName("should PATCH the tenant-scoped webhook by name")
    void shouldPatchWebhookByName() throws Exception {

      httpClient.setResponse(
          200,
          "{\"metadata\":{\"id\":\"wh-001\"},\"tenantId\":\""
              + TENANT_ID
              + "\",\"name\":\"github-push\",\"sourceName\":\"github\","
              + "\"eventKeyExpression\":\"body.sha\",\"authType\":\"HMAC\"}");

      WebhookDto result =
          webhooksClient.update(
              "github-push", new WebhookUpdateOpts("body.sha", null, Map.of("k", "v"), null));

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("PATCH");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/stable/tenants/" + TENANT_ID + "/webhooks/github-push");
      assertThat(result.eventKeyExpression()).isEqualTo("body.sha");
    }
  }

  @Nested
  @DisplayName("delete - delete a webhook by name")
  class DeleteTest {

    @Test
    @DisplayName("should DELETE the tenant-scoped webhook by name")
    void shouldDeleteWebhookByName() throws Exception {

      httpClient.setResponse(200, "{}");

      boolean result = webhooksClient.delete("github-push");

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("DELETE");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/stable/tenants/" + TENANT_ID + "/webhooks/github-push");
      assertThat(result).isTrue();
    }
  }

  @Nested
  @DisplayName("fail-fast - tenantId must be configured")
  class FailFastTest {

    @Test
    @DisplayName("null tenantId should throw HatchetArgumentException without sending a request")
    void nullTenantId_shouldThrowWithoutRequest() {
      WebhooksClient client = new DefaultWebhooksClient(transport, null);
      assertThatThrownBy(() -> client.list()).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("blank tenantId should throw HatchetArgumentException without sending a request")
    void blankTenantId_shouldThrowWithoutRequest() {
      WebhooksClient client = new DefaultWebhooksClient(transport, " ");
      assertThatThrownBy(() -> client.create(WebhookCreateOpts.basic("n", "s", "e", "u", "p")))
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("all methods should fail fast when tenantId is missing")
    void allMethods_shouldFailFast() {
      WebhooksClient client = new DefaultWebhooksClient(transport, null);
      assertThatThrownBy(() -> client.get("n")).isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> client.delete("n")).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }
  }
}
