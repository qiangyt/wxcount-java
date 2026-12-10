/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.es;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.transport.rest5_client.low_level.Rest5Client;
import java.util.concurrent.ExecutorService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class ElasticsearchAutoConfigurationTest {

  private final ApplicationContextRunner baseRunner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(ElasticsearchAutoConfiguration.class))
          .withBean(Rest5Client.class, () -> mock(Rest5Client.class))
          .withPropertyValues("wxcount.infra.es.thread-pool-size=4");

  @Nested
  @DisplayName("ElasticsearchClient Bean creation")
  class BeanCreation {

    @Test
    @DisplayName("creates ElasticsearchClient Bean when Rest5Client present")
    void createsElasticsearchClientBean() {
      baseRunner.run(
          ctx -> {
            assertThat(ctx).hasSingleBean(ElasticsearchClient.class);
            assertThat(ctx.getBean(ElasticsearchClient.class)).isNotNull();
          });
    }

    @Test
    @DisplayName("does not create ElasticsearchClient Bean when Rest5Client missing")
    void noBeans_whenRest5ClientMissing() {
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(ElasticsearchAutoConfiguration.class))
          .run(
              ctx -> {
                assertThat(ctx).doesNotHaveBean(ElasticsearchClient.class);
              });
    }
  }

  @Nested
  @DisplayName("BoundedExecutor thread pool config")
  class ThreadPoolConfig {

    @Test
    @DisplayName("esClientExecutor Bean created and is an ExecutorService")
    void createsExecutorServiceBean() {
      baseRunner.run(
          ctx -> {
            assertThat(ctx).hasBean("esClientExecutor");
            var executor = ctx.getBean("esClientExecutor");
            assertThat(executor).isInstanceOf(ExecutorService.class);
          });
    }

    @Test
    @DisplayName("thread pool size configurable via wxcount.infra.es.thread-pool-size")
    void threadPoolSizeFromConfig() {
      baseRunner.run(
          ctx -> {
            var props = ctx.getBean(EsProperties.class);
            assertThat(props.getThreadPoolSize()).isEqualTo(4);
          });
    }

    @Test
    @DisplayName("does not create esClientExecutor and shutdown hook when Rest5Client missing")
    void noExecutor_whenRest5ClientMissing() {
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(ElasticsearchAutoConfiguration.class))
          .run(
              ctx -> {
                assertThat(ctx).doesNotHaveBean("esClientExecutor");
                assertThat(ctx).doesNotHaveBean("esExecutorShutdownHook");
              });
    }
  }

  @Nested
  @DisplayName("@ConditionalOnMissingBean override")
  class ConditionalOverride {

    @Test
    @DisplayName("custom ElasticsearchClient Bean overrides default config")
    void customClientOverridesDefault() {
      var customClient = mock(ElasticsearchClient.class);
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(ElasticsearchAutoConfiguration.class))
          .withBean(Rest5Client.class, () -> mock(Rest5Client.class))
          .withBean(ElasticsearchClient.class, () -> customClient)
          .run(
              ctx -> {
                assertThat(ctx).hasSingleBean(ElasticsearchClient.class);
                assertThat(ctx.getBean(ElasticsearchClient.class)).isSameAs(customClient);
              });
    }

    @Test
    @DisplayName("custom esClientExecutor Bean overrides default config")
    void customExecutorOverridesDefault() {
      var customExecutor = mock(ExecutorService.class);
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(ElasticsearchAutoConfiguration.class))
          .withBean(Rest5Client.class, () -> mock(Rest5Client.class))
          .withBean("esClientExecutor", ExecutorService.class, () -> customExecutor)
          .run(
              ctx -> {
                assertThat(ctx.getBean("esClientExecutor")).isSameAs(customExecutor);
              });
    }
  }

  @Configuration
  static class CustomElasticsearchClientConfig {

    @Bean
    public ElasticsearchClient elasticsearchClient() {
      return mock(ElasticsearchClient.class);
    }
  }
}
