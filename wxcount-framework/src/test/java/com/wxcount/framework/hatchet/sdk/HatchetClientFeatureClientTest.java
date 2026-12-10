package com.wxcount.framework.hatchet.sdk;

import com.hatchet.v1.workflows.AdminServiceGrpc;
import com.hatchet.workflows.WorkflowServiceGrpc.WorkflowServiceBlockingV2Stub;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class HatchetClientFeatureClientTest {

  @Mock private WorkflowServiceBlockingV2Stub workflowStub;
  @Mock private AdminServiceGrpc.AdminServiceBlockingV2Stub adminStub;
  @Mock private PojoStructMapper mapper;

  private HatchetClient hatchetClient;

  @BeforeEach
  void setUp() {
    hatchetClient = new HatchetClient(workflowStub, adminStub, mapper);
  }

  @Nested
  @DisplayName("懒加载：首次访问返回非 null")
  class LazyLoadingTest {

    @Test
    @DisplayName("crons() 首次调用返回非 null CronsClient")
    void crons_firstCall_returnsNonNull() {
      CronsClient result = hatchetClient.crons();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("schedules() 首次调用返回非 null SchedulesClient")
    void schedules_firstCall_returnsNonNull() {
      SchedulesClient result = hatchetClient.schedules();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("rateLimits() 首次调用返回非 null RateLimitsClient")
    void rateLimits_firstCall_returnsNonNull() {
      RateLimitsClient result = hatchetClient.rateLimits();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("runs() 首次调用返回非 null RunsClient")
    void runs_firstCall_returnsNonNull() {
      RunsClient result = hatchetClient.runs();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("workers() 首次调用返回非 null WorkersClient")
    void workers_firstCall_returnsNonNull() {
      WorkersClient result = hatchetClient.workers();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("workflows() 首次调用返回非 null WorkflowsClient")
    void workflows_firstCall_returnsNonNull() {
      WorkflowsClient result = hatchetClient.workflows();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("filters() 首次调用返回非 null FiltersClient")
    void filters_firstCall_returnsNonNull() {
      FiltersClient result = hatchetClient.filters();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("logs() 首次调用返回非 null LogsClient")
    void logs_firstCall_returnsNonNull() {
      LogsClient result = hatchetClient.logs();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("webhooks() 首次调用返回非 null WebhooksClient")
    void webhooks_firstCall_returnsNonNull() {
      WebhooksClient result = hatchetClient.webhooks();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("metrics() 首次调用返回非 null MetricsClient")
    void metrics_firstCall_returnsNonNull() {
      MetricsClient result = hatchetClient.metrics();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("cel() 首次调用返回非 null CelClient")
    void cel_firstCall_returnsNonNull() {
      CelClient result = hatchetClient.cel();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("tenant() 首次调用返回非 null TenantClient")
    void tenant_firstCall_returnsNonNull() {
      TenantClient result = hatchetClient.tenant();
      assertThat(result).isNotNull();
    }
  }

  @Nested
  @DisplayName("单例缓存：多次调用返回同一实例")
  class SingletonCacheTest {

    @Test
    @DisplayName("crons() 多次调用返回同一实例")
    void crons_multipleCalls_returnsSameInstance() {
      CronsClient first = hatchetClient.crons();
      CronsClient second = hatchetClient.crons();
      assertThat(second).isSameAs(first);
    }

    @Test
    @DisplayName("schedules() 多次调用返回同一实例")
    void schedules_multipleCalls_returnsSameInstance() {
      SchedulesClient first = hatchetClient.schedules();
      SchedulesClient second = hatchetClient.schedules();
      assertThat(second).isSameAs(first);
    }

    @Test
    @DisplayName("rateLimits() 多次调用返回同一实例")
    void rateLimits_multipleCalls_returnsSameInstance() {
      RateLimitsClient first = hatchetClient.rateLimits();
      RateLimitsClient second = hatchetClient.rateLimits();
      assertThat(second).isSameAs(first);
    }

    @Test
    @DisplayName("runs() 多次调用返回同一实例")
    void runs_multipleCalls_returnsSameInstance() {
      RunsClient first = hatchetClient.runs();
      RunsClient second = hatchetClient.runs();
      assertThat(second).isSameAs(first);
    }

    @Test
    @DisplayName("workers() 多次调用返回同一实例")
    void workers_multipleCalls_returnsSameInstance() {
      WorkersClient first = hatchetClient.workers();
      WorkersClient second = hatchetClient.workers();
      assertThat(second).isSameAs(first);
    }

    @Test
    @DisplayName("workflows() 多次调用返回同一实例")
    void workflows_multipleCalls_returnsSameInstance() {
      WorkflowsClient first = hatchetClient.workflows();
      WorkflowsClient second = hatchetClient.workflows();
      assertThat(second).isSameAs(first);
    }

    @Test
    @DisplayName("filters() 多次调用返回同一实例")
    void filters_multipleCalls_returnsSameInstance() {
      FiltersClient first = hatchetClient.filters();
      FiltersClient second = hatchetClient.filters();
      assertThat(second).isSameAs(first);
    }

    @Test
    @DisplayName("logs() 多次调用返回同一实例")
    void logs_multipleCalls_returnsSameInstance() {
      LogsClient first = hatchetClient.logs();
      LogsClient second = hatchetClient.logs();
      assertThat(second).isSameAs(first);
    }

    @Test
    @DisplayName("webhooks() 多次调用返回同一实例")
    void webhooks_multipleCalls_returnsSameInstance() {
      WebhooksClient first = hatchetClient.webhooks();
      WebhooksClient second = hatchetClient.webhooks();
      assertThat(second).isSameAs(first);
    }

    @Test
    @DisplayName("metrics() 多次调用返回同一实例")
    void metrics_multipleCalls_returnsSameInstance() {
      MetricsClient first = hatchetClient.metrics();
      MetricsClient second = hatchetClient.metrics();
      assertThat(second).isSameAs(first);
    }

    @Test
    @DisplayName("cel() 多次调用返回同一实例")
    void cel_multipleCalls_returnsSameInstance() {
      CelClient first = hatchetClient.cel();
      CelClient second = hatchetClient.cel();
      assertThat(second).isSameAs(first);
    }

    @Test
    @DisplayName("tenant() 多次调用返回同一实例")
    void tenant_multipleCalls_returnsSameInstance() {
      TenantClient first = hatchetClient.tenant();
      TenantClient second = hatchetClient.tenant();
      assertThat(second).isSameAs(first);
    }
  }
}
