/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.it.support;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.kailash.client.test.KailashSlot;
import com.wxcount.kailash.client.test.KailashSlotExtension;
import com.wxcount.kailash.plugin.pg.PgSlotSpec;
import com.wxcount.kailash.plugin.rabbitmq.RabbitmqSlotSpec;
import com.wxcount.kailash.sdk.dto.Slot;
import com.wxcount.kailash.sdk.dto.SlotCredentials;
import com.wxcount.kailash.sdk.dto.SlotSpec;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.test.context.DynamicPropertyRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@DisplayName("GroupBootstrap - 静态纯逻辑与失败路径")
class GroupBootstrapStaticsTest {

  @Test
  @DisplayName("registerSlot 登记后 takeSlot 取出同一实例；takeSlot 是移除语义（二次取返回 null）")
  void takeSlot_registered_returnsThenRemoves() {
    KailashSlot slot = mock(KailashSlot.class);
    String slotId = "slot-ut-statics-" + System.nanoTime();
    try {
      GroupBootstrap.registerSlot(slotId, slot);

      assertThat(GroupBootstrap.takeSlot(slotId)).isSameAs(slot);

      assertThat(GroupBootstrap.takeSlot(slotId)).isNull();
    } finally {

      GroupBootstrap.takeSlot(slotId);
    }
  }

  @Test
  @DisplayName("takeSlot 未登记的 slotId → null（不抛异常，由 cleanup 留痕跳过）")
  void takeSlot_unknownId_returnsNull() {
    assertThat(GroupBootstrap.takeSlot("slot-ut-no-such-" + System.nanoTime())).isNull();
  }

  @Test
  @DisplayName("bootstrap：tenantBucketPrefix=null → BadRequestException（不触网）")
  void bootstrap_nullPrefix_throws() {
    GroupSpec spec = new GroupSpec("ut", List.of(), false, null);
    DynamicPropertyRegistry registry = (name, supplier) -> {};

    assertThatThrownBy(() -> GroupBootstrap.bootstrap(registry, spec, null))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("tenantBucketPrefix");
  }

  @Test
  @DisplayName("bootstrap：tenantBucketPrefix=blank → BadRequestException（不触网）")
  void bootstrap_blankPrefix_throws() {
    GroupSpec spec = new GroupSpec("ut", List.of(), false, null);
    DynamicPropertyRegistry registry = (name, supplier) -> {};

    assertThatThrownBy(() -> GroupBootstrap.bootstrap(registry, spec, "   "))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("tenantBucketPrefix");
  }

  @Test
  @DisplayName("requireE2ePassword：null → InternalErrorException，消息含补配指引")
  void requireE2ePassword_null_throws() {
    assertThatThrownBy(() -> GroupBootstrap.requireE2ePassword(null))
        .isInstanceOf(InternalErrorException.class)
        .hasMessageContaining("KAILASH_CLIENT_PASSWORD")
        .hasMessageContaining("build.py");
  }

  @Test
  @DisplayName("requireE2ePassword：空白（含纯空格）→ InternalErrorException")
  void requireE2ePassword_blank_throws() {
    assertThatThrownBy(() -> GroupBootstrap.requireE2ePassword(""))
        .isInstanceOf(InternalErrorException.class)
        .hasMessageContaining("KAILASH_CLIENT_PASSWORD");
    assertThatThrownBy(() -> GroupBootstrap.requireE2ePassword("   "))
        .isInstanceOf(InternalErrorException.class)
        .hasMessageContaining("KAILASH_CLIENT_PASSWORD");
  }

  @Test
  @DisplayName("requireE2ePassword：合法值原样返回")
  void requireE2ePassword_valid_returnsValue() {
    assertThat(GroupBootstrap.requireE2ePassword("some-secret")).isEqualTo("some-secret");
  }

  @Test
  @DisplayName("resolveKailashBaseUrl：host/port 任一缺失或空白 → InternalErrorException，消息含补配指引")
  void resolveKailashBaseUrl_missing_throws() {
    assertThatThrownBy(() -> GroupBootstrap.resolveKailashBaseUrl(null, "48080"))
        .isInstanceOf(InternalErrorException.class)
        .hasMessageContaining("KAILASH_HOST")
        .hasMessageContaining("build.py");
    assertThatThrownBy(() -> GroupBootstrap.resolveKailashBaseUrl("10.255.0.1", null))
        .isInstanceOf(InternalErrorException.class)
        .hasMessageContaining("KAILASH_API_PORT");
    assertThatThrownBy(() -> GroupBootstrap.resolveKailashBaseUrl("   ", "48080"))
        .isInstanceOf(InternalErrorException.class)
        .hasMessageContaining("KAILASH_API_PORT");
    assertThatThrownBy(() -> GroupBootstrap.resolveKailashBaseUrl("10.255.0.1", "  "))
        .isInstanceOf(InternalErrorException.class)
        .hasMessageContaining("KAILASH_API_PORT");
  }

  @Test
  @DisplayName("resolveKailashBaseUrl：host+port 合法 → 组装 http://host:port")
  void resolveKailashBaseUrl_valid_composesUrl() {
    assertThat(GroupBootstrap.resolveKailashBaseUrl("10.255.0.1", "48080"))
        .isEqualTo("http://10.255.0.1:48080");
  }

  @Test
  @DisplayName("extractHost：null / 无 scheme / 标准 URL / 有 scheme 无端口 四态契约")
  void extractHost_fourStates() {
    assertThat(GroupBootstrap.extractHost(null)).isEqualTo("localhost");

    assertThat(GroupBootstrap.extractHost("localhost:6379")).isEqualTo("localhost");
    assertThat(GroupBootstrap.extractHost("redis://redis.example.com:16379"))
        .isEqualTo("redis.example.com");

    assertThat(GroupBootstrap.extractHost("redis://redis.internal")).isEqualTo("redis.internal");
  }

  @Test
  @DisplayName("extractPort：null / 无 scheme / 标准 URL / 有 scheme 无端口 四态契约")
  void extractPort_fourStates() {
    assertThat(GroupBootstrap.extractPort(null)).isEqualTo("6379");
    assertThat(GroupBootstrap.extractPort("localhost:16379")).isEqualTo("6379");
    assertThat(GroupBootstrap.extractPort("redis://redis.example.com:16379")).isEqualTo("16379");
    assertThat(GroupBootstrap.extractPort("redis://redis.internal")).isEqualTo("6379");
  }

  @Test
  @DisplayName("bootstrap：租户非空建 suffix 映射后 Flyway 连库失败 → 包装 InternalErrorException fail-fast")
  void bootstrap_tenantsFlywayConnectFailure_failsFastWrapped() {
    GroupSpec spec = new GroupSpec("ut", List.of("ta"), false, null);
    String pgSlotId = "slot-ut-bootstrap-" + System.nanoTime();

    KailashSlotExtension pgExt = mock(KailashSlotExtension.class);
    KailashSlot pgSlot = mock(KailashSlot.class);
    Slot pgSlotDto = mock(Slot.class);
    when(pgExt.slot()).thenReturn(pgSlot);
    when(pgSlot.slot()).thenReturn(pgSlotDto);
    when(pgSlotDto.slotId()).thenReturn(pgSlotId);

    when(pgExt.endpoint()).thenReturn("jdbc:postgresql://127.0.0.1:1/ut");
    when(pgExt.credentials()).thenReturn(new SlotCredentials("ut-user", "ut-pass", null));

    try (MockedStatic<KailashSlotExtension> kailash = mockStatic(KailashSlotExtension.class)) {
      kailash
          .when(
              () ->
                  KailashSlotExtension.forSpec(
                      anyString(), any(SlotSpec.class), anyBoolean(), anyString(), anyString()))
          .thenReturn(pgExt);

      assertThatThrownBy(() -> GroupBootstrap.bootstrap((name, supplier) -> {}, spec, "tenant-"))
          .isInstanceOf(InternalErrorException.class)
          .hasMessageContaining("[GroupBootstrap] bootstrap failed, group=ut")

          .hasCauseInstanceOf(Exception.class);
    } finally {

      GroupBootstrap.takeSlot(pgSlotId);
    }
  }

  @Test
  @DisplayName("rabbitSpec：category=rabbitmq；caller 字段已填、TTL=900、后缀透传")
  void rabbitSpec_fillsCallerAndTimeout() {
    RabbitmqSlotSpec spec = GroupBootstrap.rabbitSpec("it_suffix");
    assertThat(spec.category()).isEqualTo("rabbitmq");
    assertThat(spec.vhostName()).isEqualTo("it_suffix");
    assertThat(spec.timeoutSeconds()).isEqualTo(900);
    assertThat(spec.callerApp()).isNotBlank();
    assertThat(spec.callerRun()).isNotBlank();
  }

  @Test
  @DisplayName("rabbitUri：endpoint+凭证+vhost → amqp://user:pass@host:port/vhost（与生产配置同形）")
  void rabbitUri_composesAmqpUri() {
    String uri =
        GroupBootstrap.rabbitUri(
            "amqp://10.255.0.1:15672",
            new SlotCredentials("ku_ab12cd34", "pw123456", null),
            "kg_87e4aac9_it_suffix");
    assertThat(uri).isEqualTo("amqp://ku_ab12cd34:pw123456@10.255.0.1:15672/kg_87e4aac9_it_suffix");
  }

  @Test
  @DisplayName("rabbitUri：slot 未 acquire（slot()=null）→ InternalErrorException fail-fast")
  void rabbitUri_notAcquired_failsFast() {
    KailashSlotExtension notAcquired = GroupBootstrap.rabbitExtension("ut_not_acquired");
    assertThatThrownBy(() -> GroupBootstrap.rabbitUri(notAcquired))
        .isInstanceOf(InternalErrorException.class)
        .hasMessageContaining("acquireNow");
  }

  @Test
  @DisplayName(
      "pgExtension：捕获 spec = PgSlotSpec（schemaSuffix 透传、createSchemaPrivilege=true、caller/TTL 已填）")
  void pgExtension_buildsPrivilegedPgSpec() {
    try (MockedStatic<KailashSlotExtension> kailash = mockStatic(KailashSlotExtension.class)) {
      KailashSlotExtension ext = mock(KailashSlotExtension.class);
      kailash
          .when(
              () ->
                  KailashSlotExtension.forSpecWithoutSnapshot(
                      anyString(), any(SlotSpec.class), anyString(), anyString()))
          .thenReturn(ext);

      assertThat(GroupBootstrap.pgExtension("ut_pg_ext")).isSameAs(ext);

      ArgumentCaptor<SlotSpec> specCaptor = ArgumentCaptor.forClass(SlotSpec.class);
      kailash.verify(
          () ->
              KailashSlotExtension.forSpecWithoutSnapshot(
                  anyString(), specCaptor.capture(), anyString(), anyString()));
      PgSlotSpec spec = (PgSlotSpec) specCaptor.getValue();
      assertThat(spec.category()).isEqualTo("postgresql");
      assertThat(spec.schemaSuffix()).isEqualTo("ut_pg_ext");

      assertThat(spec.createSchemaPrivilege()).isEqualTo(Boolean.TRUE);
      assertThat(spec.timeoutSeconds()).isEqualTo(900);
      assertThat(spec.callerApp()).isNotBlank();
      assertThat(spec.callerRun()).isNotBlank();
    }
  }
}
