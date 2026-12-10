package com.wxcount.framework.infra.minio;

import io.minio.BucketExistsArgs;
import io.minio.MinioClient;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.health.contributor.Status;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MinioHealthIndicatorTest {

  private static final String BUCKET = "test-bucket";

  @Mock private MinioClient minioClient;

  private MinioHealthIndicator healthIndicator;

  @BeforeEach
  void setUp() {
    healthIndicator = new MinioHealthIndicator(minioClient, BUCKET, Duration.ofSeconds(5));
  }

  @Test
  @DisplayName("MinIO 默认 bucket 存在时返回 UP 状态")
  void healthUp_whenBucketExists() throws Exception {
    when(minioClient.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);

    var health = healthIndicator.health();
    assertThat(health.getStatus()).isEqualTo(Status.UP);
    assertThat(health.getDetails()).containsEntry("bucket", BUCKET);
  }

  @Test
  @DisplayName("MinIO 默认 bucket 不存在时返回 DOWN 状态")
  void healthDown_whenBucketMissing() throws Exception {
    when(minioClient.bucketExists(any(BucketExistsArgs.class))).thenReturn(false);

    var health = healthIndicator.health();
    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails()).containsKey("error");
  }

  @Test
  @DisplayName("MinIO 连接失败时返回 DOWN 状态")
  void healthDown_whenConnectionFails() {
    healthIndicator = new MinioHealthIndicator(null, BUCKET, Duration.ofSeconds(5));
    var health = healthIndicator.health();
    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails()).containsKey("error");
  }

  @Test
  @DisplayName("MinIO 健康检查超时时返回 DOWN 状态")
  void healthDown_whenTimeout() throws Exception {
    healthIndicator = new MinioHealthIndicator(minioClient, BUCKET, Duration.ofMillis(50));
    when(minioClient.bucketExists(any(BucketExistsArgs.class)))
        .thenAnswer(
            inv -> {
              Thread.sleep(2000);
              return false;
            });

    var health = healthIndicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails().get("error").toString()).contains("timeout");
  }
}
