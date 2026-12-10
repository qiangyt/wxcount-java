package com.wxcount.framework.hatchet.sdk;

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
  @DisplayName("upsert - 创建或更新限流规则")
  class UpsertTest {

    @Test
    @DisplayName("应返回创建的限流规则")
    void shouldReturnCreatedRateLimit() throws Exception {

      httpClient.setResponse(200, "{\"key\":\"workflow:wf-001\",\"limit\":10,\"duration\":60}");

      RateLimitCreateOpts opts = new RateLimitCreateOpts("workflow:wf-001", 10, 60);
      RateLimitDto result = rateLimitsClient.upsert(opts);

      assertThat(result).isNotNull();
      assertThat(result.key()).isEqualTo("workflow:wf-001");
      assertThat(result.limit()).isEqualTo(10);
      assertThat(result.duration()).isEqualTo(60);
    }

    @Test
    @DisplayName("更新已有 key 应成功")
    void shouldUpdateExistingKey() throws Exception {

      httpClient.setResponse(200, "{\"key\":\"step:step-001\",\"limit\":5,\"duration\":30}");
      RateLimitCreateOpts createOpts = new RateLimitCreateOpts("step:step-001", 5, 30);
      RateLimitDto created = rateLimitsClient.upsert(createOpts);

      httpClient.setResponse(200, "{\"key\":\"step:step-001\",\"limit\":20,\"duration\":120}");
      RateLimitCreateOpts updateOpts = new RateLimitCreateOpts("step:step-001", 20, 120);
      RateLimitDto updated = rateLimitsClient.upsert(updateOpts);

      assertThat(updated.key()).isEqualTo("step:step-001");
      assertThat(updated.limit()).isEqualTo(20);
      assertThat(updated.duration()).isEqualTo(120);
    }

    @Test
    @DisplayName("HTTP 4xx 应抛 HatchetRpcException")
    void http4xx_shouldThrowHatchetRpcException() {

      httpClient.setResponse(400, "{\"error\":\"invalid limit value\"}");

      RateLimitCreateOpts opts = new RateLimitCreateOpts("bad-key", -1, 60);
      assertThatThrownBy(() -> rateLimitsClient.upsert(opts))
          .isInstanceOf(HatchetRpcException.class)
          .hasMessageContaining("400");
    }
  }

  @Nested
  @DisplayName("list - 列出所有限流规则")
  class ListTest {

    @Test
    @DisplayName("应返回限流规则列表")
    void shouldReturnRateLimitList() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"key\":\"workflow:wf-001\",\"limit\":10,\"duration\":\"60\"},{\"key\":\"step:step-001\",\"limit\":5,\"duration\":\"30\"}],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RateLimitDto> result = rateLimitsClient.list();

      assertThat(result).hasSize(2);
      assertThat(result.get(0).key()).isEqualTo("workflow:wf-001");
      assertThat(result.get(1).key()).isEqualTo("step:step-001");
    }

    @Test
    @DisplayName("应按 workflow ID 过滤")
    void shouldFilterByWorkflowId() throws Exception {

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"key\":\"workflow:wf-001\",\"limit\":10,\"duration\":\"60\"}],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RateLimitDto> result = rateLimitsClient.list("wf-001");

      assertThat(result).hasSize(1);
      assertThat(result.get(0).key()).startsWith("workflow:wf-001");
    }

    @Test
    @DisplayName("空列表应返回空集合")
    void emptyList_shouldReturnEmptyCollection() throws Exception {

      httpClient.setResponse(
          200, "{\"rows\":[],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");

      List<RateLimitDto> result = rateLimitsClient.list();

      assertThat(result).isEmpty();
    }
  }

  @Nested
  @DisplayName("Upsert/List 流程 - 端到端测试")
  class UpsertListFlowTest {

    @Test
    @DisplayName("完整流程：upsert → list → upsert(update) → list")
    void fullUpsertListFlow_shouldWorkCorrectly() throws Exception {

      httpClient.setResponse(200, "{\"key\":\"workflow:wf-e2e\",\"limit\":10,\"duration\":60}");
      RateLimitCreateOpts createOpts = new RateLimitCreateOpts("workflow:wf-e2e", 10, 60);
      RateLimitDto created = rateLimitsClient.upsert(createOpts);
      assertThat(created).isNotNull();
      assertThat(created.key()).isEqualTo("workflow:wf-e2e");

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"key\":\"workflow:wf-e2e\",\"limit\":10,\"duration\":\"60\"}],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");
      List<RateLimitDto> list = rateLimitsClient.list();
      assertThat(list).anyMatch(r -> r.key().equals("workflow:wf-e2e"));

      httpClient.setResponse(200, "{\"key\":\"workflow:wf-e2e\",\"limit\":20,\"duration\":120}");
      RateLimitCreateOpts updateOpts = new RateLimitCreateOpts("workflow:wf-e2e", 20, 120);
      RateLimitDto updated = rateLimitsClient.upsert(updateOpts);
      assertThat(updated.limit()).isEqualTo(20);
      assertThat(updated.duration()).isEqualTo(120);

      httpClient.setResponse(
          200,
          "{\"rows\":[{\"key\":\"workflow:wf-e2e\",\"limit\":20,\"duration\":\"120\"}],\"pagination\":{\"current_page\":1,\"next_page\":1,\"num_pages\":1}}");
      List<RateLimitDto> afterUpdate = rateLimitsClient.list();
      assertThat(afterUpdate).anyMatch(r -> r.key().equals("workflow:wf-e2e") && r.limit() == 20);
    }
  }
}
