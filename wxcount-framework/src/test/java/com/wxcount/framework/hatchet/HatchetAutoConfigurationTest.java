package com.wxcount.framework.hatchet;

import com.wxcount.framework.hatchet.sdk.HatchetClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HatchetAutoConfigurationTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(HatchetAutoConfiguration.class));

  @Test
  void whenEnabledNotSet_noBeansCreated() {
    runner.run(
        ctx -> {
          assertThat(ctx).doesNotHaveBean(HatchetProperties.class);
          assertThat(ctx).doesNotHaveBean(HatchetChannelManager.class);
        });
  }

  @Test
  void whenEnabledFalse_noBeansCreated() {
    runner
        .withPropertyValues("wxcount.framework.hatchet.enabled=false")
        .run(
            ctx -> {
              assertThat(ctx).doesNotHaveBean(HatchetChannelManager.class);
            });
  }

  @Test
  void whenEnabledTrue_channelManagerCreated() {
    runner
        .withPropertyValues(
            "wxcount.framework.hatchet.enabled=true",
            "wxcount.framework.hatchet.host=hatchet",
            "wxcount.framework.hatchet.port=7078",
            "wxcount.framework.hatchet.token=Bearer test-token")
        .run(
            ctx -> {
              assertThat(ctx).hasSingleBean(HatchetProperties.class);
              assertThat(ctx).hasSingleBean(HatchetChannelManager.class);
              var props = ctx.getBean(HatchetProperties.class);
              assertThat(props.getHost()).isEqualTo("hatchet");
              assertThat(props.getPort()).isEqualTo(7078);
              assertThat(props.getToken()).isEqualTo("Bearer test-token");
              assertThat(props.isEnabled()).isTrue();
            });
  }

  @Test
  void whenTlsEnabled_channelManagerUsesTls() {
    runner
        .withPropertyValues(
            "wxcount.framework.hatchet.enabled=true", "wxcount.framework.hatchet.tls.enabled=true")
        .run(
            ctx -> {
              var manager = ctx.getBean(HatchetChannelManager.class);
              assertThat(manager.isTlsEnabled()).isTrue();
            });
  }

  @Test
  void whenHeartbeatIntervalSet_durationBound() {
    runner
        .withPropertyValues(
            "wxcount.framework.hatchet.enabled=true",
            "wxcount.framework.hatchet.heartbeat-interval=15s")
        .run(
            ctx -> {
              var props = ctx.getBean(HatchetProperties.class);
              assertThat(props.getHeartbeatInterval()).isEqualTo(java.time.Duration.ofSeconds(15));
            });
  }

  @Test
  void whenRestApiUrlSet_propertyBound() {
    runner
        .withPropertyValues(
            "wxcount.framework.hatchet.enabled=true",
            "wxcount.framework.hatchet.rest-api-url=http://hatchet:8888")
        .run(
            ctx -> {
              var props = ctx.getBean(HatchetProperties.class);
              assertThat(props.getRestApiUrl()).isEqualTo("http://hatchet:8888");
            });
  }

  @Test
  void whenRestApiUrlAndTokenConfigured_hatchetClientHasRestTransport() {
    runner
        .withPropertyValues(
            "wxcount.framework.hatchet.enabled=true",
            "wxcount.framework.hatchet.host=hatchet",
            "wxcount.framework.hatchet.port=7078",
            "wxcount.framework.hatchet.token=Bearer test-token",
            "wxcount.framework.hatchet.rest-api-url=http://hatchet:8888")
        .run(
            ctx -> {
              assertThat(ctx).hasSingleBean(HatchetClient.class);
              HatchetClient client = ctx.getBean(HatchetClient.class);

              assertThatThrownBy(() -> client.runs().restore(null))
                  .isInstanceOf(com.wxcount.framework.hatchet.sdk.HatchetArgumentException.class)
                  .hasMessageContaining("taskExternalId");
            });
  }

  @Test
  void whenRestApiUrlAbsent_hatchetClientIsGrpcOnly() {
    runner
        .withPropertyValues(
            "wxcount.framework.hatchet.enabled=true",
            "wxcount.framework.hatchet.host=hatchet",
            "wxcount.framework.hatchet.port=7078",
            "wxcount.framework.hatchet.token=Bearer test-token",

            "wxcount.framework.hatchet.rest-api-url=")
        .run(
            ctx -> {
              assertThat(ctx).hasSingleBean(HatchetClient.class);
              HatchetClient client = ctx.getBean(HatchetClient.class);

              assertThatThrownBy(() -> client.runs().restore("any-id"))
                  .isInstanceOf(com.wxcount.framework.hatchet.sdk.HatchetStateException.class)
                  .hasMessageContaining("gRPC mode");
            });
  }
}
