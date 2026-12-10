/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.http.message.BasicClassicHttpResponse;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("HatchetClient.ofRest")
class HatchetClientOfRestTest {

  private static final String REST_URL = "http://localhost:8080";
  private static final String TENANT_ID = "tenant-xyz";
  private static final String BEARER_TOKEN = "token-abc";

  @Test
  @DisplayName("blank restUrl should throw HatchetArgumentException")
  void ofRest_blankRestUrl_shouldThrow() {
    assertThatThrownBy(
            () -> HatchetClient.ofRest(null, TENANT_ID, BEARER_TOKEN, new FakeHttpClient()))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("baseUrl must not be blank");
    assertThatThrownBy(
            () -> HatchetClient.ofRest(" ", TENANT_ID, BEARER_TOKEN, new FakeHttpClient()))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("baseUrl must not be blank");
  }

  @Test
  @DisplayName("blank bearerToken should throw HatchetArgumentException")
  void ofRest_blankBearerToken_shouldThrow() {
    assertThatThrownBy(() -> HatchetClient.ofRest(REST_URL, TENANT_ID, null, new FakeHttpClient()))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("bearerToken must not be blank");
    assertThatThrownBy(() -> HatchetClient.ofRest(REST_URL, TENANT_ID, "", new FakeHttpClient()))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("bearerToken must not be blank");
  }

  @Test
  @DisplayName("null httpClient should throw HatchetArgumentException")
  void ofRest_nullHttpClient_shouldThrow() {
    assertThatThrownBy(() -> HatchetClient.ofRest(REST_URL, TENANT_ID, BEARER_TOKEN, null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("httpClient must not be null");
  }

  @Test
  @DisplayName("valid args should return REST mode client with usable feature client")
  void ofRest_validArgs_shouldReturnRestModeClient() {
    HatchetClient client =
        HatchetClient.ofRest(REST_URL, TENANT_ID, BEARER_TOKEN, new FakeHttpClient());

    assertThat(client).isNotNull();
    assertThat(client.runs()).isNotNull();
  }

  @Test
  @DisplayName("null tenantId should defer fail-fast to tenant-scoped call")
  void ofRest_nullTenantId_shouldDeferFailFastToTenantScopedCall() {
    HatchetClient client = HatchetClient.ofRest(REST_URL, null, BEARER_TOKEN, new FakeHttpClient());

    assertThatThrownBy(() -> client.runs().branchDurableTask("task-1", 1L, 1L))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("tenantId must not be null or blank")
        .hasMessageContaining("branchDurableTask");
  }

  @Test
  @DisplayName("tenant-scoped call should use held tenantId, bearerToken and restUrl")
  void ofRest_tenantScopedCall_shouldUseHeldArgs() throws Exception {
    FakeHttpClient httpClient = new FakeHttpClient();
    httpClient.setResponse(200, "{\"taskExternalId\":\"task-1\",\"nodeId\":7,\"branchId\":42}");
    HatchetClient client = HatchetClient.ofRest(REST_URL, TENANT_ID, BEARER_TOKEN, httpClient);

    BranchResult result = client.runs().branchDurableTask("task-1", 7L, 42L);

    assertThat(result.taskExternalId()).isEqualTo("task-1");
    assertThat(result.nodeId()).isEqualTo(7L);
    assertThat(result.branchId()).isEqualTo(42L);
    assertThat(httpClient.lastRequest).isNotNull();
    assertThat(httpClient.lastRequest.getMethod()).isEqualTo("POST");
    assertThat(httpClient.lastRequest.getUri().toString())
        .isEqualTo(REST_URL + "/api/v1/stable/tenants/" + TENANT_ID + "/durable-tasks/branch");
    assertThat(httpClient.lastRequest.getFirstHeader("Authorization").getValue())
        .isEqualTo("Bearer " + BEARER_TOKEN);
  }

  static final class FakeHttpClient extends CloseableHttpClient {

    private CloseableHttpResponse response;
    ClassicHttpRequest lastRequest;

    void setResponse(int status, String body) {
      BasicClassicHttpResponse basic = new BasicClassicHttpResponse(status);
      basic.setEntity(new StringEntity(body, StandardCharsets.UTF_8));
      this.response = CloseableHttpResponse.adapt(basic);
    }

    @Override
    protected CloseableHttpResponse doExecute(
        HttpHost target, ClassicHttpRequest request, HttpContext context) {
      this.lastRequest = request;
      return response;
    }

    @Override
    public void close() throws IOException {

    }

    @Override
    public void close(org.apache.hc.core5.io.CloseMode closeMode) {

    }
  }
}
