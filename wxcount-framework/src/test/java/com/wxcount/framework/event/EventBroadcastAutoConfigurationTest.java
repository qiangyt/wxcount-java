package com.wxcount.framework.event;

import com.wxcount.common.json.Jackson;
import com.wxcount.common.json.JacksonHelper;
import com.wxcount.framework.tenant.TenantContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class EventBroadcastAutoConfigurationTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(EventBroadcastAutoConfiguration.class))
          .withBean(Jackson.class, () -> JacksonHelper.DEFAULT)
          .withBean(TenantContext.class, () -> mock(TenantContext.class))
          .withBean(StringRedisTemplate.class, () -> mock(StringRedisTemplate.class))
          .withBean(
              RedisMessageListenerContainer.class, () -> mock(RedisMessageListenerContainer.class));

  @Test
  @DisplayName("默认装配：enabled 未设 → matchIfMissing → EventBroadcaster + 依赖 bean 注册")
  void default_beans_registered() {
    runner.run(
        ctx -> {
          assertThat(ctx).hasSingleBean(EventBroadcaster.class);
          assertThat(ctx).hasSingleBean(BroadcastChannelRouter.class);
          assertThat(ctx).hasSingleBean(BroadcastMessageSerializer.class);
        });
  }

  @Test
  @DisplayName("enabled=false → 不装配 EventBroadcaster 及依赖")
  void disabled_no_beans() {
    runner
        .withPropertyValues("wxcount.event.broadcast.enabled=false")
        .run(
            ctx -> {
              assertThat(ctx).doesNotHaveBean(EventBroadcaster.class);
              assertThat(ctx).doesNotHaveBean(BroadcastChannelRouter.class);
              assertThat(ctx).doesNotHaveBean(BroadcastMessageSerializer.class);
            });
  }

  @Test
  @DisplayName("properties 默认值：enabled=true + excludeSelf=true")
  void properties_defaults() {
    runner.run(
        ctx -> {
          EventBroadcastProperties props = ctx.getBean(EventBroadcastProperties.class);
          assertThat(props.isEnabled()).isTrue();
          assertThat(props.isExcludeSelf()).isTrue();
        });
  }

  @Test
  @DisplayName("exclude-self=false → properties.isExcludeSelf()=false")
  void exclude_self_false_configured() {
    runner
        .withPropertyValues("wxcount.event.broadcast.exclude-self=false")
        .run(
            ctx -> {
              EventBroadcastProperties props = ctx.getBean(EventBroadcastProperties.class);
              assertThat(props.isExcludeSelf()).isFalse();
            });
  }
}
