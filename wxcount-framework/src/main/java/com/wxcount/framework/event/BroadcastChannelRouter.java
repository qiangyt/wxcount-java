/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event;

import com.wxcount.framework.tenant.TenantContext;

public class BroadcastChannelRouter {

  private static final String TENANT_CHANNEL_FORMAT = "t:%s:events:%s";

  private static final String GLOBAL_CHANNEL_FORMAT = "events:%s";

  private final TenantContext tenantContext;

  private final String globalChannelPrefix;

  public BroadcastChannelRouter(TenantContext tenantContext, String globalChannelPrefix) {
    this.tenantContext = tenantContext;
    this.globalChannelPrefix =
        globalChannelPrefix == null || globalChannelPrefix.isBlank() ? "" : globalChannelPrefix;
  }

  public String tenantChannel(String topic) {
    String code = tenantContext.getCurrentTenantCode();
    if (globalChannelPrefix.isEmpty()) {
      return String.format(TENANT_CHANNEL_FORMAT, code, topic);
    }
    return "t:" + code + ":events:" + globalChannelPrefix + ":" + topic;
  }

  public String globalChannel(String topic) {
    if (globalChannelPrefix.isEmpty()) {
      return String.format(GLOBAL_CHANNEL_FORMAT, topic);
    }
    return "events:" + globalChannelPrefix + ":" + topic;
  }
}
