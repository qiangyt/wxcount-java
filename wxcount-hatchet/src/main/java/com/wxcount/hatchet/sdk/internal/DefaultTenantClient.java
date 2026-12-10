/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.TenantClient;
import com.wxcount.hatchet.sdk.TenantDto;

public final class DefaultTenantClient implements TenantClient {

  private final HatchetRestTransport transport;

  public DefaultTenantClient(HatchetRestTransport transport) {
    this.transport = transport;
  }

  @Override
  public TenantDto get(String tenantId) {
    return transport.get("/api/v1/tenants/" + tenantId, TenantDto.class);
  }
}
