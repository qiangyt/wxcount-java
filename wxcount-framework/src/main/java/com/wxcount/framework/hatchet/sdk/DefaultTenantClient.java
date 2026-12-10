package com.wxcount.framework.hatchet.sdk;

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
