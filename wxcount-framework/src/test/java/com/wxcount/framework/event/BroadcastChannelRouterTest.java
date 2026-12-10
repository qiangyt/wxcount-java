/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event;

import com.wxcount.framework.tenant.TenantContext;
import com.wxcount.framework.tenant.TenantContextNotSetException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BroadcastChannelRouterTest {

  private TenantContext tenantContext;
  private BroadcastChannelRouter router;

  @BeforeEach
  void setUp() {
    tenantContext = mock(TenantContext.class);
    router = new BroadcastChannelRouter(tenantContext, "");
  }

  @Test
  @DisplayName("tenantChannel: current code -> t:<code>:events:<topic>")
  void tenant_channel_uses_current_tenant() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("guolian");

    assertThat(router.tenantChannel("config.reload")).isEqualTo("t:guolian:events:config.reload");
  }

  @Test
  @DisplayName("globalChannel: -> events:<topic> (no tenant prefix)")
  void global_channel_no_tenant_prefix() {
    assertThat(router.globalChannel("config.reload.global"))
        .isEqualTo("events:config.reload.global");
  }

  @Test
  @DisplayName("globalChannel: empty prefix -> legacy format events:<topic> unchanged char-by-char")
  void globalChannel_emptyPrefix_keepsLegacyFormat() {
    var r = new BroadcastChannelRouter(tenantContext, "");
    assertThat(r.globalChannel("acl.cache.invalidate")).isEqualTo("events:acl.cache.invalidate");
  }

  @Test
  @DisplayName("globalChannel: non-empty prefix -> events:<prefix>:<topic>")
  void globalChannel_withPrefix_insertsPrefixSegment() {
    var r = new BroadcastChannelRouter(tenantContext, "shared_it_iam_12345");
    assertThat(r.globalChannel("acl.cache.invalidate"))
        .isEqualTo("events:shared_it_iam_12345:acl.cache.invalidate");
  }

  @Test
  @DisplayName("globalChannel: null prefix normalized to empty -> legacy format events:<topic>")
  void globalChannel_nullPrefix_treatedAsEmpty() {
    var r = new BroadcastChannelRouter(tenantContext, null);
    assertThat(r.globalChannel("tenant.changed")).isEqualTo("events:tenant.changed");
  }

  @Test
  @DisplayName("tenantChannel: non-empty prefix -> t:<code>:events:<prefix>:<topic>")
  void tenantChannel_withSlotPrefix() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("guolian");
    var r = new BroadcastChannelRouter(tenantContext, "kg_abc12345");

    assertThat(r.tenantChannel("config.reload"))
        .isEqualTo("t:guolian:events:kg_abc12345:config.reload");
  }

  @Test
  @DisplayName(
      "tenantChannel: empty prefix -> legacy format t:<code>:events:<topic> unchanged char-by-char")
  void tenantChannel_emptyPrefix_fallsBackToLegacyFormat() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("guolian");
    var r = new BroadcastChannelRouter(tenantContext, "");

    assertThat(r.tenantChannel("config.reload")).isEqualTo("t:guolian:events:config.reload");
  }

  @Test
  @DisplayName(
      "tenantChannel: null prefix normalized to empty -> legacy format t:<code>:events:<topic>")
  void tenantChannel_nullPrefix_treatedAsEmpty() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("guolian");
    var r = new BroadcastChannelRouter(tenantContext, null);

    assertThat(r.tenantChannel("tenant.changed")).isEqualTo("t:guolian:events:tenant.changed");
  }

  @Test
  @DisplayName("tenantChannel: no TenantContext -> fail-fast throws TenantContextNotSetException")
  void tenant_channel_no_context_fail_fast() {
    when(tenantContext.getCurrentTenantCode())
        .thenThrow(new TenantContextNotSetException("tenant context not set"));

    assertThatThrownBy(() -> router.tenantChannel("config.reload"))
        .isInstanceOf(TenantContextNotSetException.class);
  }
}
