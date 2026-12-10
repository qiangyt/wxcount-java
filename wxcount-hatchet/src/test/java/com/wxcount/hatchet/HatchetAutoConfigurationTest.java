/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.wxcount.hatchet.sdk.HatchetClient;
import io.grpc.ManagedChannel;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HatchetAutoConfigurationTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(HatchetAutoConfiguration.class));

  private final ListAppender<ILoggingEvent> channelLogEvents = new ListAppender<>();
  private final Logger channelLogger =
      (Logger) LoggerFactory.getLogger(HatchetChannelManager.class);

  @BeforeEach
  void captureChannelManagerLogs() {
    channelLogEvents.start();
    channelLogger.addAppender(channelLogEvents);
  }

  @AfterEach
  void releaseChannelManagerLogs() {
    channelLogger.detachAppender(channelLogEvents);
    channelLogEvents.stop();
  }

  private long initializedChannelLogCount() {
    return channelLogEvents.list.stream()
        .filter(e -> e.getFormattedMessage().startsWith("Hatchet channel initialized"))
        .count();
  }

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
        .withPropertyValues("wxcount.hatchet.enabled=false")
        .run(
            ctx -> {
              assertThat(ctx).doesNotHaveBean(HatchetChannelManager.class);
            });
  }

  @Test
  void whenEnabledTrue_channelManagerCreated() {
    runner
        .withPropertyValues(
            "wxcount.hatchet.enabled=true",
            "wxcount.hatchet.host=hatchet",
            "wxcount.hatchet.port=7078",
            "wxcount.hatchet.token=Bearer test-token")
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
  void whenEnabledTrue_channelIsInitializedOnceAndClosedWithContext() {
    AtomicReference<ManagedChannel> channelRef = new AtomicReference<>();

    runner
        .withPropertyValues(
            "wxcount.hatchet.enabled=true",
            "wxcount.hatchet.host=hatchet",
            "wxcount.hatchet.port=7078")
        .run(
            ctx -> {
              assertThat(initializedChannelLogCount())
                  .as("channels created for one context")
                  .isEqualTo(1);

              ManagedChannel channel = ctx.getBean(HatchetChannelManager.class).getChannel();
              assertThat(channel.isShutdown()).isFalse();
              assertThat(initializedChannelLogCount())
                  .as("getChannel() must not create a second channel")
                  .isEqualTo(1);
              channelRef.set(channel);
            });

    assertThat(channelRef.get()).isNotNull();
    assertThat(channelRef.get().isShutdown())
        .as("the context's channel is shut down when the context closes")
        .isTrue();
  }

  @Test
  void whenTlsEnabled_channelManagerUsesTls() {
    runner
        .withPropertyValues("wxcount.hatchet.enabled=true", "wxcount.hatchet.tls.enabled=true")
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
            "wxcount.hatchet.enabled=true", "wxcount.hatchet.heartbeat-interval=15s")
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
            "wxcount.hatchet.enabled=true", "wxcount.hatchet.rest-api-url=http://hatchet:8888")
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
            "wxcount.hatchet.enabled=true",
            "wxcount.hatchet.host=hatchet",
            "wxcount.hatchet.port=7078",
            "wxcount.hatchet.token=Bearer test-token",
            "wxcount.hatchet.rest-api-url=http://hatchet:8888")
        .run(
            ctx -> {
              assertThat(ctx).hasSingleBean(HatchetClient.class);
              HatchetClient client = ctx.getBean(HatchetClient.class);

              assertThatThrownBy(() -> client.runs().restore(null))
                  .isInstanceOf(com.wxcount.hatchet.sdk.HatchetArgumentException.class)
                  .hasMessageContaining("taskExternalId");
            });
  }

  @Test
  void whenRestApiUrlAbsent_hatchetClientIsGrpcOnly() {
    runner
        .withPropertyValues(
            "wxcount.hatchet.enabled=true",
            "wxcount.hatchet.host=hatchet",
            "wxcount.hatchet.port=7078",
            "wxcount.hatchet.token=Bearer test-token",

            "wxcount.hatchet.rest-api-url=")
        .run(
            ctx -> {
              assertThat(ctx).hasSingleBean(HatchetClient.class);
              HatchetClient client = ctx.getBean(HatchetClient.class);

              assertThatThrownBy(() -> client.runs().restore("any-id"))
                  .isInstanceOf(com.wxcount.hatchet.sdk.HatchetStateException.class)
                  .hasMessageContaining("gRPC mode");
            });
  }

  @Test
  void whenTenantAccessorPresentButNoManagementClient_workerManagerSkipped() {
    runner
        .withBean(
            TenantAccessor.class,
            () ->
                new TenantAccessor() {
                  @Override
                  public java.util.List<TenantInfo> findActiveTenants() {
                    return java.util.List.of();
                  }

                  @Override
                  public java.util.Optional<TenantInfo> findByCode(String code) {
                    return java.util.Optional.empty();
                  }

                  @Override
                  public void updateHatchetCredentials(
                      String code, String hatchetTenantId, String hatchetToken) {}
                })
        .withPropertyValues(
            "wxcount.hatchet.enabled=true",
            "wxcount.hatchet.host=hatchet",
            "wxcount.hatchet.port=7078",
            "wxcount.hatchet.token=Bearer test-token",

            "wxcount.hatchet.rest-api-url=")
        .run(
            ctx -> {

              assertThat(ctx).hasBean("hatchetTenantWorkerManager");
              Object bean = ctx.getBean("hatchetTenantWorkerManager");
              assertThat(bean.getClass().getSimpleName())
                  .as(
                      "manager bean method returns null when managementClient is absent (Spring registers a NullBean placeholder)")
                  .isEqualTo("NullBean");
            });
  }
}
