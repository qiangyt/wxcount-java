/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.events.EventsServiceGrpc;
import com.hatchet.v1.workflows.AdminServiceGrpc;
import com.hatchet.workflows.WorkflowServiceGrpc;
import com.wxcount.hatchet.sdk.EventPublisher;
import com.wxcount.hatchet.sdk.HatchetClient;
import com.wxcount.hatchet.sdk.PojoStructMapper;
import com.wxcount.hatchet.sdk.TraceContextPropagator;
import com.wxcount.hatchet.sdk.TriggerBuilder;
import com.wxcount.hatchet.sdk.internal.HatchetMetrics;
import com.wxcount.hatchet.sdk.internal.HatchetObservationHandler;
import com.wxcount.hatchet.sdk.internal.HatchetRestTransport;
import io.grpc.ManagedChannel;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnClass(ManagedChannel.class)
@ConditionalOnProperty(prefix = "wxcount.hatchet", name = "enabled", havingValue = "true")
@AutoConfigureAfter(
    name = "org.springframework.boot.actuate.autoconfigure.metrics.MetricsAutoConfiguration")
@EnableConfigurationProperties(HatchetProperties.class)
@SuppressWarnings({

  "PMD.CouplingBetweenObjects"
})
public class HatchetAutoConfiguration {

  @Bean
  @ConditionalOnMissingBean
  public HatchetChannelManager hatchetChannelManager(HatchetProperties properties) {
    HatchetChannelManager manager = new HatchetChannelManager(properties);
    manager.init();
    return manager;
  }

  @Bean
  @ConditionalOnMissingBean
  public CloseableHttpClient hatchetHttpClient() {
    RequestConfig requestConfig =
        RequestConfig.custom()
            .setConnectTimeout(Timeout.ofSeconds(10))
            .setConnectionRequestTimeout(Timeout.ofSeconds(10))
            .setResponseTimeout(Timeout.ofSeconds(30))
            .build();
    return HttpClients.custom()
        .setDefaultRequestConfig(requestConfig)
        .evictIdleConnections(TimeValue.ofSeconds(30))
        .build();
  }

  @Bean
  @ConditionalOnMissingBean
  public TraceContextPropagator hatchetTraceContextPropagator(
      ObjectProvider<Tracer> tracerProvider, ObjectProvider<Propagator> propagatorProvider) {
    Tracer tracer = tracerProvider.getIfAvailable();
    Propagator propagator = propagatorProvider.getIfAvailable();
    if (tracer == null || propagator == null) {
      return TraceContextPropagator.noOp();
    }
    return new TraceContextPropagator(tracer, propagator);
  }

  @Bean
  @ConditionalOnMissingBean
  public HatchetObservationHandler hatchetObservationHandler(
      ObjectProvider<Tracer> tracerProvider) {
    Tracer tracer = tracerProvider.getIfAvailable();
    if (tracer == null) {
      return HatchetObservationHandler.noOp();
    }
    return new HatchetObservationHandler(tracer);
  }

  @Bean
  @ConditionalOnMissingBean
  public HatchetClient hatchetClient(
      HatchetChannelManager channelManager,
      HatchetProperties properties,
      CloseableHttpClient httpClient,
      ObjectProvider<TraceContextPropagator> traceContextPropagatorProvider) {
    String restApiUrl = properties.getRestApiUrl();
    String token = properties.getToken();
    HatchetRestTransport restTransport = null;
    if (restApiUrl != null && !restApiUrl.isBlank() && token != null && !token.isBlank()) {
      restTransport = new HatchetRestTransport(restApiUrl, token, httpClient);
    }
    TraceContextPropagator tcp = traceContextPropagatorProvider.getIfAvailable();
    return new HatchetClient(
        WorkflowServiceGrpc.newBlockingV2Stub(channelManager.getChannel()),
        AdminServiceGrpc.newBlockingV2Stub(channelManager.getChannel()),
        new PojoStructMapper(),
        restTransport,
        properties.getTenantId(),
        tcp);
  }

  @Bean
  @ConditionalOnMissingBean
  public EventPublisher hatchetEventPublisher(HatchetChannelManager channelManager) {
    return new EventPublisher(EventsServiceGrpc.newBlockingStub(channelManager.getChannel()));
  }

  @Bean
  @ConditionalOnMissingBean
  public HatchetWorkerBootstrap hatchetWorkerBootstrap(
      HatchetChannelManager channelManager,
      HatchetProperties properties,
      ObjectProvider<HatchetMetrics> metricsProvider,
      ObjectProvider<TraceContextPropagator> traceContextPropagatorProvider,
      ObjectProvider<ObservationRegistry> observationRegistryProvider,
      ObjectProvider<HatchetObservationHandler> hatchetObservationHandlerProvider) {
    HatchetWorkerBootstrap bootstrap = new HatchetWorkerBootstrap(channelManager.getChannel());
    bootstrap.setDurableSlots(properties.getDurableSlots());
    HatchetMetrics metrics = metricsProvider.getIfAvailable();
    if (metrics != null) {
      bootstrap.bindMetrics(metrics);
    }
    TraceContextPropagator tcp = traceContextPropagatorProvider.getIfAvailable();
    if (tcp != null) {
      bootstrap.setTraceContextPropagator(tcp);
    }
    ObservationRegistry registry = observationRegistryProvider.getIfAvailable();
    if (registry != null) {
      bootstrap.setObservationRegistry(registry);
    }
    HatchetObservationHandler handler = hatchetObservationHandlerProvider.getIfAvailable();
    if (handler != null) {
      bootstrap.setHatchetObservationHandler(handler);
    }
    return bootstrap;
  }

  @Bean
  @ConditionalOnMissingBean
  public HatchetMetrics hatchetMetrics(ObjectProvider<MeterRegistry> registryProvider) {
    MeterRegistry registry = registryProvider.getIfAvailable();
    if (registry == null) {
      registry = new SimpleMeterRegistry();
    }
    return new HatchetMetrics(registry);
  }

  @Bean(destroyMethod = "close")
  @ConditionalOnMissingBean
  public HatchetTenantChannelFactory hatchetTenantChannelFactory(HatchetProperties properties) {

    return new HatchetTenantChannelFactory(
        (tenantCode, channel) -> {}, properties.getHost(), properties.getPort());
  }

  @Bean(destroyMethod = "close")
  @ConditionalOnMissingBean
  public HatchetManagementClient hatchetManagementClient(HatchetProperties properties) {
    if (properties.getRestApiUrl() == null || properties.getRestApiUrl().isBlank()) {
      return null;
    }
    return HatchetManagementClient.create(properties);
  }

  @Bean(destroyMethod = "close")
  @ConditionalOnMissingBean
  @ConditionalOnBean(TenantAccessor.class)

  @SuppressWarnings("PMD.CloseResource")
  public HatchetTenantWorkerManager hatchetTenantWorkerManager(
      TenantAccessor tenantAccessor,
      HatchetTenantChannelFactory channelFactory,
      ObjectProvider<HatchetManagementClient> managementClientProvider,
      ApplicationContext applicationContext,
      HatchetClient hatchetClient,
      HatchetProperties properties) {
    HatchetManagementClient managementClient = managementClientProvider.getIfAvailable();
    if (managementClient == null) {

      return null;
    }
    HatchetTenantWorkerManager manager =
        new HatchetTenantWorkerManager(
            tenantAccessor,
            channelFactory,
            managementClient,
            applicationContext,
            hatchetClient,
            properties.getHeartbeatInterval());
    manager.start();
    return manager;
  }
}
