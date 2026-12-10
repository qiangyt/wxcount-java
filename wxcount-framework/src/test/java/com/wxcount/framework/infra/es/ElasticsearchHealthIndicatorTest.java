package com.wxcount.framework.infra.es;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.transport.endpoints.BooleanResponse;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.health.contributor.Status;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ElasticsearchHealthIndicatorTest {

  @Mock private ElasticsearchClient elasticsearchClient;

  private ElasticsearchHealthIndicator healthIndicator;

  @BeforeEach
  void setUp() {
    healthIndicator = new ElasticsearchHealthIndicator(elasticsearchClient, Duration.ofSeconds(5));
  }

  @Test
  @DisplayName("ES 连接正常时返回 UP 状态")
  void healthUp_whenConnected() throws Exception {
    when(elasticsearchClient.ping()).thenReturn(new BooleanResponse(true));

    var health = healthIndicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.UP);
  }

  @Test
  @DisplayName("ES 连接失败时返回 DOWN 状态")
  void healthDown_whenConnectionFails() throws Exception {
    doThrow(new RuntimeException("connection refused")).when(elasticsearchClient).ping();

    var health = healthIndicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails()).containsKey("error");
  }

  @Test
  @DisplayName("ES ping 异常时返回 DOWN 状态并包含错误信息")
  void healthDown_withErrorDetails() throws Exception {
    doThrow(new RuntimeException("timeout")).when(elasticsearchClient).ping();

    var health = healthIndicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails().get("error").toString()).contains("timeout");
  }

  @Test
  @DisplayName("ES 健康检查超时时返回 DOWN 状态")
  void healthDown_whenTimeout() throws Exception {
    healthIndicator = new ElasticsearchHealthIndicator(elasticsearchClient, Duration.ofMillis(50));
    when(elasticsearchClient.ping())
        .thenAnswer(
            inv -> {
              Thread.sleep(2000);
              return new BooleanResponse(true);
            });

    var health = healthIndicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails().get("error").toString()).contains("timeout");
  }
}
