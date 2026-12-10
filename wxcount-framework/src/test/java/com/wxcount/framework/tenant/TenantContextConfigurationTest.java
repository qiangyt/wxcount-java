package com.wxcount.framework.tenant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class TenantContextConfigurationTest {

  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(TenantContextConfiguration.class));

  @Test
  @DisplayName("装配 bean 名 threadLocalTenantContext，类型为 TenantContext 接口")
  void shouldAssembleThreadLocalTenantContextBean() {
    contextRunner.run(
        context -> {
          assertThat(context).hasBean("threadLocalTenantContext");
          assertThat(context).hasSingleBean(TenantContext.class);
          assertThat(context.getBean("threadLocalTenantContext"))
              .isInstanceOf(ThreadLocalTenantContext.class);
        });
  }

  @Test
  @DisplayName("threadLocalTenantContext 为单例：两次按名取到同一实例")
  void threadLocalTenantContextIsSingleton() {
    contextRunner.run(
        context -> {
          TenantContext first = context.getBean("threadLocalTenantContext", TenantContext.class);
          TenantContext second = context.getBean("threadLocalTenantContext", TenantContext.class);
          assertThat(first).isSameAs(second);
        });
  }
}
