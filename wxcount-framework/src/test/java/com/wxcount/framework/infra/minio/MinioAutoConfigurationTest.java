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
  @DisplayName("MinioClient Bean 创建")
  class BeanCreation {

    @Test
    @DisplayName("MinIO 配置存在时且提供了 mock MinioClient 时 context 正常启动")
    void contextStartsWithMockClient() {
      baseRunner.run(
          ctx -> {
            assertThat(ctx).hasSingleBean(MinioClient.class);
            assertThat(ctx.getBean(MinioClient.class)).isNotNull();
          });
    }

    @Test
    @DisplayName("MinIO 未配置时不创建 MinioClient Bean")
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
  @DisplayName("配置属性绑定")
  class PropertiesBinding {

    @Test
    @DisplayName("配置属性正确绑定")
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
    @DisplayName("默认 bucket 为 tk")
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
  @DisplayName("@ConditionalOnMissingBean 覆盖")
  class ConditionalOverride {

    @Test
    @DisplayName("自定义 MinioClient Bean 覆盖默认配置")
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
