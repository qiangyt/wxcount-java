/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.es;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.JsonpMapper;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest5_client.Rest5ClientTransport;
import co.elastic.clients.transport.rest5_client.low_level.Rest5Client;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(
    afterName =
        "org.springframework.boot.elasticsearch.autoconfigure.ElasticsearchRestClientAutoConfiguration")
@ConditionalOnClass(ElasticsearchClient.class)
@EnableConfigurationProperties(EsProperties.class)
@SuppressWarnings("PMD.DoNotUseThreads")
public class ElasticsearchAutoConfiguration {

  @Bean
  @ConditionalOnBean(Rest5Client.class)
  @ConditionalOnMissingBean
  public JsonpMapper esJsonpMapper() {

    ObjectMapper esMapper =
        new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    return new JacksonJsonpMapper(esMapper);
  }

  @Bean
  @ConditionalOnBean(Rest5Client.class)
  @ConditionalOnMissingBean
  public ElasticsearchClient elasticsearchClient(
      Rest5Client rest5Client, JsonpMapper esJsonpMapper) {
    Rest5ClientTransport transport = new Rest5ClientTransport(rest5Client, esJsonpMapper);
    return new ElasticsearchClient(transport);
  }

  @Bean("esClientExecutor")
  @ConditionalOnBean(Rest5Client.class)
  @ConditionalOnMissingBean(name = "esClientExecutor")
  public ExecutorService esClientExecutor(EsProperties properties) {
    int poolSize = properties.getThreadPoolSize();
    return Executors.newFixedThreadPool(
        poolSize, Thread.ofPlatform().name("es-client-", 0).factory());
  }

  @Bean
  @ConditionalOnBean(name = "esClientExecutor")
  public EsExecutorShutdownHook esExecutorShutdownHook(ExecutorService esClientExecutor) {
    return new EsExecutorShutdownHook(esClientExecutor);
  }

  @Bean
  @ConditionalOnBean(ElasticsearchClient.class)
  @ConditionalOnMissingBean
  public ElasticsearchHealthIndicator elasticsearchHealthIndicator(
      ElasticsearchClient elasticsearchClient, EsProperties properties) {
    return new ElasticsearchHealthIndicator(elasticsearchClient, properties.getHealthTimeout());
  }

  static class EsExecutorShutdownHook implements DisposableBean {

    private final ExecutorService executor;

    EsExecutorShutdownHook(ExecutorService executor) {
      this.executor = executor;
    }

    @Override
    public void destroy() {
      executor.shutdown();
      try {
        if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
          executor.shutdownNow();
        }
      } catch (InterruptedException e) {
        executor.shutdownNow();
        Thread.currentThread().interrupt();
      }
    }
  }
}
