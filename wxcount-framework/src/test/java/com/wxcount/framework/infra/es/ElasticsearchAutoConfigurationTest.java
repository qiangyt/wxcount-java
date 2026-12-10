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
  @DisplayName("ElasticsearchClient Bean 创建")
  class BeanCreation {

    @Test
    @DisplayName("Rest5Client 存在时自动创建 ElasticsearchClient Bean")
    void createsElasticsearchClientBean() {
      baseRunner.run(
          ctx -> {
            assertThat(ctx).hasSingleBean(ElasticsearchClient.class);
            assertThat(ctx.getBean(ElasticsearchClient.class)).isNotNull();
          });
    }

    @Test
    @DisplayName("Rest5Client 不存在时不创建 ElasticsearchClient Bean")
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
  @DisplayName("BoundedExecutor 线程池配置")
  class ThreadPoolConfig {

    @Test
    @DisplayName("esClientExecutor Bean 创建且为 ExecutorService")
    void createsExecutorServiceBean() {
      baseRunner.run(
          ctx -> {
            assertThat(ctx).hasBean("esClientExecutor");
            var executor = ctx.getBean("esClientExecutor");
            assertThat(executor).isInstanceOf(ExecutorService.class);
          });
    }

    @Test
    @DisplayName("线程池大小可通过 wxcount.infra.es.thread-pool-size 配置")
    void threadPoolSizeFromConfig() {
      baseRunner.run(
          ctx -> {
            var props = ctx.getBean(EsProperties.class);
            assertThat(props.getThreadPoolSize()).isEqualTo(4);
          });
    }

    @Test
    @DisplayName("Rest5Client 不存在时不创建 esClientExecutor 与关闭钩子")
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
  @DisplayName("@ConditionalOnMissingBean 覆盖")
  class ConditionalOverride {

    @Test
    @DisplayName("自定义 ElasticsearchClient Bean 覆盖默认配置")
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
    @DisplayName("自定义 esClientExecutor Bean 覆盖默认配置")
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
