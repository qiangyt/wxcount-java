/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.RateLimitDto;
import com.wxcount.hatchet.sdk.RateLimitsClient;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("RateLimitsClient")
class RateLimitsClientTest {

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private RateLimitsClient rateLimitsClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    rateLimitsClient = new DefaultRateLimitsClient(transport, "test-tenant-id");
  }

  @Nested
  @DisplayName("list - list all rate limit rules")
  class ListTest {

    @Test
    @DisplayName("should GET the tenant-scoped rate-limits endpoint and map v0.105.16 rows")
    void shouldGetTenantScopedRateLimitList() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"key\":\"workflow:wf-001\",\"tenantId\":\"test-tenant-id\","
              + "\"limitValue\":10,\"value\":3,\"window\":\"1 MINUTE\","
              + "\"lastRefill\":\"2026-01-01T00:00:00Z\"},"
              + "{\"key\":\"step:step-001\",\"tenantId\":\"test-tenant-id\","
              + "\"limitValue\":5,\"value\":1,\"window\":\"30s\","
              + "\"lastRefill\":\"2026-01-01T00:00:00Z\"}],"
              + "\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RateLimitDto> result = rateLimitsClient.list();

      assertThat(httpClient.getLastRequest().getMethod()).isEqualTo("GET");
      assertThat(httpClient.getLastRequest().getRequestUri())
          .isEqualTo("/api/v1/tenants/test-tenant-id/rate-limits");
      assertThat(result).hasSize(2);
      assertThat(result.get(0).key()).isEqualTo("workflow:wf-001");
      assertThat(result.get(0).limit()).isEqualTo(10);
      assertThat(result.get(0).duration()).isEqualTo(60);
      assertThat(result.get(1).key()).isEqualTo("step:step-001");
      assertThat(result.get(1).limit()).isEqualTo(5);
      assertThat(result.get(1).duration()).isEqualTo(30);
    }

    @Test
    @DisplayName("empty list should return an empty collection")
    void emptyList_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(
          200, "{\"rows\":[],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RateLimitDto> result = rateLimitsClient.list();

      assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("null rows should return an empty collection")
    void nullRows_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(
          200, "{\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RateLimitDto> result = rateLimitsClient.list();

      assertThat(result).isEmpty();
    }
  }

  @Nested
  @DisplayName("fail-fast - tenantId must be configured")
  class FailFastTest {

    @Test
    @DisplayName("null tenantId should throw HatchetArgumentException without sending a request")
    void nullTenantId_shouldThrowWithoutRequest() {
      RateLimitsClient client = new DefaultRateLimitsClient(transport, null);
      assertThatThrownBy(() -> client.list()).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }

    @Test
    @DisplayName("blank tenantId should throw HatchetArgumentException without sending a request")
    void blankTenantId_shouldThrowWithoutRequest() {
      RateLimitsClient client = new DefaultRateLimitsClient(transport, " ");
      assertThatThrownBy(() -> client.list()).isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }
  }
}
