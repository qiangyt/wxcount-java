/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.CronCreateOpts;
import com.wxcount.hatchet.sdk.CronDto;
import com.wxcount.hatchet.sdk.CronListResponse;
import com.wxcount.hatchet.sdk.CronsClient;
import java.util.List;
import java.util.Locale;
import tools.jackson.core.type.TypeReference;

public final class DefaultCronsClient implements CronsClient {

  private static final TypeReference<CronListResponse> LIST_TYPE_REF = new TypeReference<>() {};

  private final HatchetRestTransport transport;
  private final String tenantId;

  public DefaultCronsClient(HatchetRestTransport transport, String tenantId) {
    this.transport = transport;
    this.tenantId = tenantId;
  }

  @Override
  public CronDto create(String workflowName, CronCreateOpts opts) {
    requireTenantId();

    String workflowSegment =
        HatchetRestTransport.encodeQueryParam(workflowName.toLowerCase(Locale.ROOT));
    return transport.post(
        "/api/v1/tenants/"
            + HatchetRestTransport.encodeQueryParam(tenantId)
            + "/workflows/"
            + workflowSegment
            + "/crons",
        opts,
        CronDto.class);
  }

  @Override
  public List<CronDto> list() {
    requireTenantId();
    CronListResponse response = transport.get(cronsPath(""), LIST_TYPE_REF);
    return response.rows() == null ? List.of() : response.rows();
  }

  @Override
  public CronDto get(String id) {
    requireTenantId();
    return transport.get(cronsPath("/" + HatchetRestTransport.encodeQueryParam(id)), CronDto.class);
  }

  @Override
  public boolean delete(String id) {
    requireTenantId();
    transport.delete(cronsPath("/" + HatchetRestTransport.encodeQueryParam(id)), Void.class);
    return true;
  }

  private String cronsPath(String suffix) {

    return "/api/v1/tenants/"
        + HatchetRestTransport.encodeQueryParam(tenantId)
        + "/workflows/crons"
        + suffix;
  }

  private void requireTenantId() {
    HatchetRestTransport.requireTenantId(tenantId, "crons client");
  }
}
