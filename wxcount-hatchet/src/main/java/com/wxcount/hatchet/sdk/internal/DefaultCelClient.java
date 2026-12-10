/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.CelClient;
import com.wxcount.hatchet.sdk.CelDebugRequestOpts;
import com.wxcount.hatchet.sdk.CelDebugResultDto;

public final class DefaultCelClient implements CelClient {

  private final HatchetRestTransport transport;
  private final String tenantId;

  public DefaultCelClient(HatchetRestTransport transport, String tenantId) {
    this.transport = transport;
    this.tenantId = tenantId;
  }

  @Override
  public CelDebugResultDto debug(CelDebugRequestOpts opts) {
    HatchetRestTransport.requireTenantId(tenantId, "cel debug");
    return transport.post(
        "/api/v1/stable/tenants/" + HatchetRestTransport.encodeQueryParam(tenantId) + "/cel/debug",
        opts,
        CelDebugResultDto.class);
  }
}
