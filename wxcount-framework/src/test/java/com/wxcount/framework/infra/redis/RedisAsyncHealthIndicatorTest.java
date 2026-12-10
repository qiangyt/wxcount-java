package com.wxcount.framework.infra.redis;

import io.lettuce.core.RedisFuture;
import io.lettuce.core.api.async.BaseRedisAsyncCommands;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.health.contributor.Status;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RedisAsyncHealthIndicatorTest {

  @Mock private BaseRedisAsyncCommands<String, String> redisAsyncCommands;

  private RedisAsyncHealthIndicator healthIndicator;

  @BeforeEach
  void setUp() {
    healthIndicator = new RedisAsyncHealthIndicator(redisAsyncCommands, Duration.ofSeconds(5));
  }

  @Test
  @DisplayName("异步 ping 成功时返回 UP 状态")
  void healthUp_whenPingSucceeds() throws Exception {
    RedisFuture<String> future = mock(RedisFuture.class);
    when(future.get(5000, TimeUnit.MILLISECONDS)).thenReturn("PONG");
    when(redisAsyncCommands.ping()).thenReturn(future);

    var health = healthIndicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.UP);
    assertThat(health.getDetails()).containsEntry("async", "OK");
  }

  @Test
  @DisplayName("异步 ping 超时时返回 DOWN 状态")
  void healthDown_whenPingTimeout() throws Exception {
    RedisFuture<String> future = mock(RedisFuture.class);
    when(future.get(5000, TimeUnit.MILLISECONDS))
        .thenThrow(new TimeoutException("async ping timed out"));
    when(redisAsyncCommands.ping()).thenReturn(future);

    var health = healthIndicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails()).containsKey("error");
  }

  @Test
  @DisplayName("异步 ping 异常时返回 DOWN 状态")
  void healthDown_whenPingThrows() throws Exception {
    when(redisAsyncCommands.ping()).thenThrow(new RuntimeException("connection refused"));

    var health = healthIndicator.health();

    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails()).containsKey("error");
  }
}
