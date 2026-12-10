/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.it.support;

import com.wxcount.kailash.client.test.KailashSlot;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

@DisplayName("GroupBootstrap - 静态纯逻辑")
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
  @DisplayName("bootstrap：tenantBucketPrefix=null → IllegalArgumentException（不触网）")
  void bootstrap_nullPrefix_throws() {
    GroupSpec spec = new GroupSpec("ut", List.of(), false, null);
    DynamicPropertyRegistry registry = (name, supplier) -> {};

    assertThatThrownBy(() -> GroupBootstrap.bootstrap(registry, spec, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("tenantBucketPrefix");
  }

  @Test
  @DisplayName("bootstrap：tenantBucketPrefix=blank → IllegalArgumentException（不触网）")
  void bootstrap_blankPrefix_throws() {
    GroupSpec spec = new GroupSpec("ut", List.of(), false, null);
    DynamicPropertyRegistry registry = (name, supplier) -> {};

    assertThatThrownBy(() -> GroupBootstrap.bootstrap(registry, spec, "   "))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("tenantBucketPrefix");
  }

  @Test
  @DisplayName("requireE2ePassword：null → IllegalStateException，消息含补配指引")
  void requireE2ePassword_null_throws() {
    assertThatThrownBy(() -> GroupBootstrap.requireE2ePassword(null))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("KAILASH_CLIENT_PASSWORD")
        .hasMessageContaining("build.py");
  }

  @Test
  @DisplayName("requireE2ePassword：空白（含纯空格）→ IllegalStateException")
  void requireE2ePassword_blank_throws() {
    assertThatThrownBy(() -> GroupBootstrap.requireE2ePassword(""))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("KAILASH_CLIENT_PASSWORD");
    assertThatThrownBy(() -> GroupBootstrap.requireE2ePassword("   "))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("KAILASH_CLIENT_PASSWORD");
  }

  @Test
  @DisplayName("requireE2ePassword：合法值原样返回")
  void requireE2ePassword_valid_returnsValue() {
    assertThat(GroupBootstrap.requireE2ePassword("some-secret")).isEqualTo("some-secret");
  }

  @Test
  @DisplayName("resolveKailashBaseUrl：host/port 任一缺失 → IllegalStateException，消息含补配指引")
  void resolveKailashBaseUrl_missing_throws() {
    assertThatThrownBy(() -> GroupBootstrap.resolveKailashBaseUrl(null, "48080"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("KAILASH_HOST")
        .hasMessageContaining("build.py");
    assertThatThrownBy(() -> GroupBootstrap.resolveKailashBaseUrl("192.168.6.143", "  "))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("KAILASH_API_PORT");
  }

  @Test
  @DisplayName("resolveKailashBaseUrl：host+port 合法 → 组装 http://host:port")
  void resolveKailashBaseUrl_valid_composesUrl() {
    assertThat(GroupBootstrap.resolveKailashBaseUrl("192.168.6.143", "48080"))
        .isEqualTo("http://192.168.6.143:48080");
  }
}
