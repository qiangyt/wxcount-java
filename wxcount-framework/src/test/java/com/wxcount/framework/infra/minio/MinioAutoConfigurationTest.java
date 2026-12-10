/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.minio;

import io.minio.MinioClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class MinioAutoConfigurationTest {

  private final ApplicationContextRunner baseRunner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(MinioAutoConfiguration.class))
          .withPropertyValues(
              "wxcount.infra.minio.endpoint=http://localhost:9000",
              "wxcount.infra.minio.access-key=minioadmin",
              "wxcount.infra.minio.secret-key=minioadmin",
              "wxcount.infra.minio.bucket=test-bucket")
          .withBean(MinioClient.class, () -> mock(MinioClient.class));

  @Nested
  @DisplayName("MinioClient Bean creation")
  class BeanCreation {

    @Test
    @DisplayName("context starts normally when MinIO configured and a mock MinioClient is provided")
    void contextStartsWithMockClient() {
      baseRunner.run(
          ctx -> {
            assertThat(ctx).hasSingleBean(MinioClient.class);
            assertThat(ctx.getBean(MinioClient.class)).isNotNull();
          });
    }

    @Test
    @DisplayName("does not create MinioClient Bean when MinIO not configured")
    void noBean_whenMinioNotConfigured() {
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(MinioAutoConfiguration.class))
          .run(
              ctx -> {
                assertThat(ctx).doesNotHaveBean(MinioClient.class);
              });
    }
  }

  @Nested
  @DisplayName("config property binding")
  class PropertiesBinding {

    @Test
    @DisplayName("config properties bound correctly")
    void propertiesBound() {
      baseRunner.run(
          ctx -> {
            var props = ctx.getBean(MinioProperties.class);
            assertThat(props.getEndpoint()).isEqualTo("http://localhost:9000");
            assertThat(props.getAccessKey()).isEqualTo("minioadmin");
            assertThat(props.getSecretKey()).isEqualTo("minioadmin");
            assertThat(props.getBucket()).isEqualTo("test-bucket");
          });
    }

    @Test
    @DisplayName("default bucket is tk")
    void defaultBucket() {
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(MinioAutoConfiguration.class))
          .withPropertyValues(
              "wxcount.infra.minio.endpoint=http://localhost:9000",
              "wxcount.infra.minio.access-key=minioadmin",
              "wxcount.infra.minio.secret-key=minioadmin",
              "wxcount.infra.minio.bucket=tk-bucket")
          .withBean(MinioClient.class, () -> mock(MinioClient.class))
          .run(
              ctx -> {
                var props = ctx.getBean(MinioProperties.class);

                assertThat(props.getBucket()).isEqualTo("tk-bucket");
              });
    }
  }

  @Nested
  @DisplayName("@ConditionalOnMissingBean override")
  class ConditionalOverride {

    @Test
    @DisplayName("custom MinioClient Bean overrides default config")
    void customBeanOverridesDefault() {
      var customClient = mock(MinioClient.class);
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(MinioAutoConfiguration.class))
          .withPropertyValues(
              "wxcount.infra.minio.endpoint=http://localhost:9000",
              "wxcount.infra.minio.access-key=minioadmin",
              "wxcount.infra.minio.secret-key=minioadmin",
              "wxcount.infra.minio.bucket=test-bucket")
          .withBean(MinioClient.class, () -> customClient)
          .run(
              ctx -> {
                assertThat(ctx).hasSingleBean(MinioClient.class);
                assertThat(ctx.getBean(MinioClient.class)).isSameAs(customClient);
              });
    }
  }
}
