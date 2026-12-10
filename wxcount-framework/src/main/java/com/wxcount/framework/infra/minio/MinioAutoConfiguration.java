/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.minio;

import io.minio.MinioClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnClass(MinioClient.class)
@ConditionalOnProperty(prefix = "wxcount.infra.minio", name = "endpoint")
@EnableConfigurationProperties(MinioProperties.class)
public class MinioAutoConfiguration {

  @Bean
  @ConditionalOnMissingBean
  public MinioClient minioClient(MinioProperties properties) {
    return MinioClient.builder()
        .endpoint(properties.getEndpoint())
        .credentials(properties.getAccessKey(), properties.getSecretKey())
        .build();
  }

  @Bean
  public BucketInitializer bucketInitializer(MinioClient minioClient, MinioProperties properties) {
    return new BucketInitializer(minioClient, properties);
  }

  @Bean
  @ConditionalOnMissingBean
  public MinioHealthIndicator minioHealthIndicator(
      MinioClient minioClient, MinioProperties properties) {
    return new MinioHealthIndicator(
        minioClient, properties.getBucket(), properties.getHealthTimeout());
  }
}
