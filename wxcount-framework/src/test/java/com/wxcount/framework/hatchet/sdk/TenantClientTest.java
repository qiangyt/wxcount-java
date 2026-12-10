package com.wxcount.framework.hatchet.sdk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("TenantClient")
class TenantClientTest {

  private MockHatchetHttpClient httpClient;
  private HatchetRestTransport transport;
  private TenantClient tenantClient;

  @BeforeEach
  void setUp() {
    httpClient = new MockHatchetHttpClient();
    transport = new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
    tenantClient = new DefaultTenantClient(transport);
  }

  @Nested
  @DisplayName("get - 获取 tenant 详情")
  class GetTest {

    @Test
    @DisplayName("应返回指定 ID 的 tenant 详情")
    void shouldReturnTenantDetails() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"tenant-001\",\"name\":\"acme-corp\",\"createdAt\":1640000000,\"updatedAt\":1640000001,\"isActive\":true}");

      TenantDto result = tenantClient.get("tenant-001");

      assertThat(result).isNotNull();
      assertThat(result.id()).isEqualTo("tenant-001");
      assertThat(result.name()).isEqualTo("acme-corp");
      assertThat(result.createdAt()).isEqualTo(1640000000L);
      assertThat(result.updatedAt()).isEqualTo(1640000001L);
      assertThat(result.isActive()).isTrue();
    }

    @Test
    @DisplayName("不存在的 ID 应抛异常")
    void nonExistentId_shouldThrowException() {

      httpClient.setResponse(404, "{\"error\":\"tenant not found\"}");

      assertThatThrownBy(() -> tenantClient.get("nonexistent"))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("404");
    }

    @Test
    @DisplayName("禁用的 tenant 应返回 isActive=false")
    void disabledTenant_shouldReturnIsActiveFalse() throws Exception {

      httpClient.setResponse(
          200,
          "{\"id\":\"tenant-001\",\"name\":\"inactive-tenant\",\"createdAt\":1640000000,\"updatedAt\":1640000001,\"isActive\":false}");

      TenantDto result = tenantClient.get("tenant-001");

      assertThat(result.isActive()).isFalse();
    }
  }
}
