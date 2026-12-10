/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.hatchet.v1.workflows.AdminServiceGrpc;
import com.hatchet.workflows.WorkflowServiceGrpc.WorkflowServiceBlockingV2Stub;
import com.wxcount.hatchet.sdk.CelClient;
import com.wxcount.hatchet.sdk.CronsClient;
import com.wxcount.hatchet.sdk.FiltersClient;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetClient;
import com.wxcount.hatchet.sdk.LogsClient;
import com.wxcount.hatchet.sdk.MetricsClient;
import com.wxcount.hatchet.sdk.PojoStructMapper;
import com.wxcount.hatchet.sdk.RateLimitsClient;
import com.wxcount.hatchet.sdk.RunsClient;
import com.wxcount.hatchet.sdk.SchedulesClient;
import com.wxcount.hatchet.sdk.TenantClient;
import com.wxcount.hatchet.sdk.WebhooksClient;
import com.wxcount.hatchet.sdk.WorkersClient;
import com.wxcount.hatchet.sdk.WorkflowsClient;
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
  @DisplayName("lazy loading: first access returns non-null")
  class LazyLoadingTest {

    @Test
    @DisplayName("crons() first call returns non-null CronsClient")
    void crons_firstCall_returnsNonNull() {
      CronsClient result = hatchetClient.crons();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("schedules() first call returns non-null SchedulesClient")
    void schedules_firstCall_returnsNonNull() {
      SchedulesClient result = hatchetClient.schedules();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("rateLimits() first call returns non-null RateLimitsClient")
    void rateLimits_firstCall_returnsNonNull() {
      RateLimitsClient result = hatchetClient.rateLimits();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("runs() first call returns non-null RunsClient")
    void runs_firstCall_returnsNonNull() {
      RunsClient result = hatchetClient.runs();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("workers() first call returns non-null WorkersClient")
    void workers_firstCall_returnsNonNull() {
      WorkersClient result = hatchetClient.workers();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("workflows() first call returns non-null WorkflowsClient")
    void workflows_firstCall_returnsNonNull() {
      WorkflowsClient result = hatchetClient.workflows();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("filters() first call returns non-null FiltersClient")
    void filters_firstCall_returnsNonNull() {
      FiltersClient result = hatchetClient.filters();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("logs() first call returns non-null LogsClient")
    void logs_firstCall_returnsNonNull() {
      LogsClient result = hatchetClient.logs();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("webhooks() first call returns non-null WebhooksClient")
    void webhooks_firstCall_returnsNonNull() {
      WebhooksClient result = hatchetClient.webhooks();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("metrics() first call returns non-null MetricsClient")
    void metrics_firstCall_returnsNonNull() {
      MetricsClient result = hatchetClient.metrics();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("cel() first call returns non-null CelClient")
    void cel_firstCall_returnsNonNull() {
      CelClient result = hatchetClient.cel();
      assertThat(result).isNotNull();
    }

    @Test
    @DisplayName("tenant() first call returns non-null TenantClient")
    void tenant_firstCall_returnsNonNull() {
      TenantClient result = hatchetClient.tenant();
      assertThat(result).isNotNull();
    }
  }

  @Nested
  @DisplayName("singleton cache: multiple calls return the same instance")
  class SingletonCacheTest {

    @Test
    @DisplayName("crons() multiple calls return the same instance")
    void crons_multipleCalls_returnsSameInstance() {
      CronsClient first = hatchetClient.crons();
      CronsClient second = hatchetClient.crons();
      assertThat(second)
          .isSameAs(first);
    }

    @Test
    @DisplayName("schedules() multiple calls return the same instance")
    void schedules_multipleCalls_returnsSameInstance() {
      SchedulesClient first = hatchetClient.schedules();
      SchedulesClient second = hatchetClient.schedules();
      assertThat(second)
          .isSameAs(first);
    }

    @Test
    @DisplayName("rateLimits() multiple calls return the same instance")
    void rateLimits_multipleCalls_returnsSameInstance() {
      RateLimitsClient first = hatchetClient.rateLimits();
      RateLimitsClient second = hatchetClient.rateLimits();
      assertThat(second)
          .isSameAs(first);
    }

    @Test
    @DisplayName("runs() multiple calls return the same instance")
    void runs_multipleCalls_returnsSameInstance() {
      RunsClient first = hatchetClient.runs();
      RunsClient second = hatchetClient.runs();
      assertThat(second)
          .isSameAs(first);
    }

    @Test
    @DisplayName("workers() multiple calls return the same instance")
    void workers_multipleCalls_returnsSameInstance() {
      WorkersClient first = hatchetClient.workers();
      WorkersClient second = hatchetClient.workers();
      assertThat(second)
          .isSameAs(first);
    }

    @Test
    @DisplayName("workflows() multiple calls return the same instance")
    void workflows_multipleCalls_returnsSameInstance() {
      WorkflowsClient first = hatchetClient.workflows();
      WorkflowsClient second = hatchetClient.workflows();
      assertThat(second)
          .isSameAs(first);
    }

    @Test
    @DisplayName("filters() multiple calls return the same instance")
    void filters_multipleCalls_returnsSameInstance() {
      FiltersClient first = hatchetClient.filters();
      FiltersClient second = hatchetClient.filters();
      assertThat(second)
          .isSameAs(first);
    }

    @Test
    @DisplayName("logs() multiple calls return the same instance")
    void logs_multipleCalls_returnsSameInstance() {
      LogsClient first = hatchetClient.logs();
      LogsClient second = hatchetClient.logs();
      assertThat(second)
          .isSameAs(first);
    }

    @Test
    @DisplayName("webhooks() multiple calls return the same instance")
    void webhooks_multipleCalls_returnsSameInstance() {
      WebhooksClient first = hatchetClient.webhooks();
      WebhooksClient second = hatchetClient.webhooks();
      assertThat(second)
          .isSameAs(first);
    }

    @Test
    @DisplayName("metrics() multiple calls return the same instance")
    void metrics_multipleCalls_returnsSameInstance() {
      MetricsClient first = hatchetClient.metrics();
      MetricsClient second = hatchetClient.metrics();
      assertThat(second)
          .isSameAs(first);
    }

    @Test
    @DisplayName("cel() multiple calls return the same instance")
    void cel_multipleCalls_returnsSameInstance() {
      CelClient first = hatchetClient.cel();
      CelClient second = hatchetClient.cel();
      assertThat(second)
          .isSameAs(first);
    }

    @Test
    @DisplayName("tenant() multiple calls return the same instance")
    void tenant_multipleCalls_returnsSameInstance() {
      TenantClient first = hatchetClient.tenant();
      TenantClient second = hatchetClient.tenant();
      assertThat(second)
          .isSameAs(first);
    }
  }

  @Nested
  @DisplayName("REST mode: factory returns Default clients wired with transport + tenantId")
  class RestModeFactoryTest {

    private HatchetClient restClient;

    @BeforeEach
    void setUpRest() {
      MockHatchetHttpClient httpClient = new MockHatchetHttpClient();
      HatchetRestTransport transport =
          new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
      restClient = new HatchetClient(transport, "test-tenant-id");
    }

    @Test
    @DisplayName("all 12 accessors construct Default*Client (tenantId passed through)")
    void allAccessors_shouldConstructDefaultClients() {
      assertThat(restClient.crons()).isInstanceOf(DefaultCronsClient.class);
      assertThat(restClient.schedules()).isInstanceOf(DefaultSchedulesClient.class);
      assertThat(restClient.rateLimits()).isInstanceOf(DefaultRateLimitsClient.class);
      assertThat(restClient.runs()).isInstanceOf(DefaultRunsClient.class);
      assertThat(restClient.workers()).isInstanceOf(DefaultWorkersClient.class);
      assertThat(restClient.workflows()).isInstanceOf(DefaultWorkflowsClient.class);
      assertThat(restClient.filters()).isInstanceOf(DefaultFiltersClient.class);
      assertThat(restClient.logs()).isInstanceOf(DefaultLogsClient.class);
      assertThat(restClient.webhooks()).isInstanceOf(DefaultWebhooksClient.class);
      assertThat(restClient.metrics()).isInstanceOf(DefaultMetricsClient.class);
      assertThat(restClient.cel()).isInstanceOf(DefaultCelClient.class);

      assertThat(restClient.tenant()).isInstanceOf(DefaultTenantClient.class);
    }

    @Test
    @DisplayName("REST client without tenantId fails fast on tenant-scoped calls")
    void restClientWithoutTenantId_shouldFailFastOnTenantScopedCalls() {
      MockHatchetHttpClient httpClient = new MockHatchetHttpClient();
      HatchetRestTransport transport =
          new HatchetRestTransport("http://localhost:8080", "test-token", httpClient);
      HatchetClient noTenantClient = new HatchetClient(transport);

      org.assertj.core.api.Assertions.assertThatThrownBy(() -> noTenantClient.schedules().list())
          .isInstanceOf(HatchetArgumentException.class);
      org.assertj.core.api.Assertions.assertThatThrownBy(() -> noTenantClient.workflows().list())
          .isInstanceOf(HatchetArgumentException.class);
      org.assertj.core.api.Assertions.assertThatThrownBy(() -> noTenantClient.logs().list(null))
          .isInstanceOf(HatchetArgumentException.class);
      org.assertj.core.api.Assertions.assertThatThrownBy(
              () -> noTenantClient.metrics().getRunsMetrics(null))
          .isInstanceOf(HatchetArgumentException.class);
      assertThat(httpClient.getLastRequest()).isNull();
    }
  }
}
