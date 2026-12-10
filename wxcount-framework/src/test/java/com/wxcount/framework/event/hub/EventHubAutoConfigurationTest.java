/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import com.wxcount.framework.event.hub.transport.TransportBindings;
import com.wxcount.framework.event.hub.transport.TransportPublisher;
import com.wxcount.framework.tenant.TenantContext;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import static org.assertj.core.api.Assertions.assertThat;

class EventHubAutoConfigurationTest {

  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(EventHubAutoConfiguration.class));

  @Test
  void shouldAssembleEventHubBeansWhenEnabledByDefault() {
    contextRunner.run(
        context -> {
          assertThat(context).hasSingleBean(EventHub.class);
          assertThat(context).hasSingleBean(DispatchEngine.class);
          assertThat(context).hasSingleBean(SubscriberRegistry.class);
          assertThat(context).hasSingleBean(SoleSelector.class);
          assertThat(context).hasSingleBean(RoundRobinSelector.class);
          assertThat(context).hasSingleBean(PrioritySelector.class);
          assertThat(context).hasSingleBean(CompositeUnicastSelector.class);
          assertThat(context).hasSingleBean(Executor.class);
          CompositeUnicastSelector composite = context.getBean(CompositeUnicastSelector.class);
          assertThat(composite).isInstanceOf(UnicastSelector.class);
          assertThat(context.getBean("compositeUnicastSelector", UnicastSelector.class))
              .isSameAs(composite);
          assertThat(context.getBeansOfType(UnicastSelector.class))
              .containsKeys(
                  "soleSelector",
                  "roundRobinSelector",
                  "prioritySelector",
                  "compositeUnicastSelector")
              .containsValue(composite);
        });
  }

  @Test
  void shouldNotAssembleEventHubBeansWhenDisabled() {
    contextRunner
        .withPropertyValues("wxcount.event.hub.enabled=false")
        .run(
            context -> {
              assertThat(context).doesNotHaveBean(EventHub.class);
              assertThat(context).doesNotHaveBean(DispatchEngine.class);
              assertThat(context).doesNotHaveBean(SubscriberRegistry.class);
              assertThat(context).doesNotHaveBean(SoleSelector.class);
              assertThat(context).doesNotHaveBean(RoundRobinSelector.class);
              assertThat(context).doesNotHaveBean(PrioritySelector.class);
              assertThat(context).doesNotHaveBean(CompositeUnicastSelector.class);
              assertThat(context).doesNotHaveBean(Executor.class);
            });
  }

  @Test
  void shouldInjectConcreteSelectorsIntoComposite() {
    contextRunner.run(
        context -> {
          CompositeUnicastSelector composite = context.getBean(CompositeUnicastSelector.class);
          SoleSelector sole = context.getBean(SoleSelector.class);
          RoundRobinSelector roundRobin = context.getBean(RoundRobinSelector.class);
          PrioritySelector priority = context.getBean(PrioritySelector.class);
          assertThat(composite).extracting("soleSelector").isSameAs(sole);
          assertThat(composite).extracting("roundRobinSelector").isSameAs(roundRobin);
          assertThat(composite).extracting("prioritySelector").isSameAs(priority);
        });
  }

  @Test
  void shouldInjectCompositeUnicastSelectorIntoDispatchEngine() {
    contextRunner.run(
        context -> {
          DispatchEngine engine = context.getBean(DispatchEngine.class);
          CompositeUnicastSelector composite = context.getBean(CompositeUnicastSelector.class);
          assertThat(engine).extracting("unicastSelector").isSameAs(composite);
        });
  }

  @Test
  void shouldInjectCompositeUnicastSelectorAsUnicastSelectorByDefault() {
    contextRunner.run(
        context -> {
          CompositeUnicastSelector composite = context.getBean(CompositeUnicastSelector.class);
          UnicastSelector selector = context.getBean(UnicastSelector.class);
          assertThat(selector).isSameAs(composite);
        });
  }

  @Test
  void shouldAssembleThreadPoolTaskExecutorWithDefaults() {
    contextRunner.run(
        context -> {
          Executor executor = context.getBean(Executor.class);
          assertThat(executor).isInstanceOf(ThreadPoolTaskExecutor.class);
          ThreadPoolTaskExecutor taskExecutor = (ThreadPoolTaskExecutor) executor;
          assertThat(taskExecutor.getCorePoolSize()).isEqualTo(2);
          assertThat(taskExecutor.getMaxPoolSize()).isEqualTo(8);
          assertThat(taskExecutor.getQueueCapacity()).isEqualTo(256);
          assertThat(taskExecutor.getThreadNamePrefix()).isEqualTo("eventhub-async-");
        });
  }

  @Test
  void shouldApplyCustomAsyncCorePoolSize() {
    contextRunner
        .withPropertyValues("wxcount.event.hub.async-core-pool-size=4")
        .run(
            context -> {
              ThreadPoolTaskExecutor executor =
                  (ThreadPoolTaskExecutor) context.getBean(Executor.class);
              assertThat(executor.getCorePoolSize()).isEqualTo(4);
            });
  }

  @Test
  void shouldApplyCustomAsyncMaxPoolSize() {
    contextRunner
        .withPropertyValues("wxcount.event.hub.async-max-pool-size=16")
        .run(
            context -> {
              ThreadPoolTaskExecutor executor =
                  (ThreadPoolTaskExecutor) context.getBean(Executor.class);
              assertThat(executor.getMaxPoolSize()).isEqualTo(16);
            });
  }

  @Test
  void shouldApplyCustomAsyncQueueCapacity() {
    contextRunner
        .withPropertyValues("wxcount.event.hub.async-queue-capacity=128")
        .run(
            context -> {
              ThreadPoolTaskExecutor executor =
                  (ThreadPoolTaskExecutor) context.getBean(Executor.class);
              assertThat(executor.getQueueCapacity()).isEqualTo(128);
            });
  }

  @Test
  void shouldApplyCustomMaxChainDepth() {
    contextRunner
        .withPropertyValues("wxcount.event.hub.max-chain-depth=10")
        .run(
            context -> {
              DispatchEngine engine = context.getBean(DispatchEngine.class);
              assertThat(engine).extracting("maxChainDepth").isEqualTo(10);
            });
  }

  @Test
  void shouldFallbackToSimpleMeterRegistryWhenAbsent() {
    contextRunner.run(
        context -> {
          DispatchEngine engine = context.getBean(DispatchEngine.class);
          assertThat(engine).extracting("meterRegistry").isInstanceOf(SimpleMeterRegistry.class);
        });
  }

  @Test
  void shouldReuseProvidedMeterRegistryWhenPresent() {
    contextRunner
        .withUserConfiguration(CustomMeterRegistryConfiguration.class)
        .run(
            context -> {
              MeterRegistry provided = context.getBean(MeterRegistry.class);
              DispatchEngine engine = context.getBean(DispatchEngine.class);
              assertThat(engine).extracting("meterRegistry").isSameAs(provided);
            });
  }

  @Test
  void shouldAssembleEmptyTransportBindingsByDefault() {
    contextRunner.run(
        context -> {
          TransportBindings bindings = context.getBean(TransportBindings.class);
          assertThat(bindings.publisher()).isEmpty();
          assertThat(bindings.subscriber()).isEmpty();

          DispatchEngine engine = context.getBean(DispatchEngine.class);
          assertThat(engine).extracting("transportBindings").isSameAs(bindings);
        });
  }

  @Test
  void shouldCollectTransportBeansIntoBindings() {
    contextRunner
        .withUserConfiguration(StubTransportConfiguration.class)
        .run(
            context -> {
              TransportBindings bindings = context.getBean(TransportBindings.class);
              TransportPublisher publisher = context.getBean(TransportPublisher.class);
              assertThat(bindings.publisher()).contains(publisher);
            });
  }

  @Test
  void shouldInjectTenantContextIntoDispatchEngineWhenPresent() {
    contextRunner
        .withUserConfiguration(StubTenantContextConfiguration.class)
        .run(
            context -> {
              TenantContext tenantContext = context.getBean(TenantContext.class);
              DispatchEngine engine = context.getBean(DispatchEngine.class);
              assertThat(engine).extracting("tenantContext").isSameAs(tenantContext);
            });
  }

  @Test
  void shouldLeaveTenantContextAbsentInDispatchEngineWhenMissing() {
    contextRunner.run(
        context -> {
          DispatchEngine engine = context.getBean(DispatchEngine.class);
          assertThat(engine).extracting("tenantContext").isNull();
        });
  }

  @Configuration
  static class CustomMeterRegistryConfiguration {

    @Bean
    MeterRegistry eventHubTestMeterRegistry() {
      return new SimpleMeterRegistry();
    }
  }

  @Configuration
  static class StubTransportConfiguration {

    @Bean
    TransportPublisher stubTransportPublisher() {
      return evt -> {};
    }
  }

  @Configuration
  static class StubTenantContextConfiguration {

    @Bean
    TenantContext stubTenantContext() {
      return new com.wxcount.framework.tenant.ThreadLocalTenantContext();
    }
  }
}
