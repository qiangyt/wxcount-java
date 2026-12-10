/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;
import tools.jackson.core.type.TypeReference;

public final class DefaultRateLimitsClient implements RateLimitsClient {

  private static final TypeReference<RateLimitListResponse> RATE_LIMIT_LIST_TYPE_REF =
      new TypeReference<>() {};

  private final HatchetRestTransport transport;
  private final String tenantId;

  public DefaultRateLimitsClient(HatchetRestTransport transport, String tenantId) {
    this.transport = transport;
    this.tenantId = tenantId;
  }

  @Override
  public RateLimitDto upsert(RateLimitCreateOpts opts) {
    return transport.put("/api/v1/rate-limits", opts, RateLimitDto.class);
  }

  @Override
  public List<RateLimitDto> list() {

    if (tenantId == null || tenantId.isBlank()) {
      throw new HatchetArgumentException(
          "tenantId must not be null or blank for rate-limits list (tenant-scoped endpoint)");
    }
    RateLimitListResponse response =
        transport.get(
            "/api/v1/tenants/" + HatchetRestTransport.encodeQueryParam(tenantId) + "/rate-limits",
            RATE_LIMIT_LIST_TYPE_REF);

    return response.rows().stream()
        .map(
            rl ->
                new RateLimitDto(rl.key(), rl.limit().intValue(), Integer.parseInt(rl.duration())))
        .collect(java.util.stream.Collectors.toList());
  }

  @Override
  public List<RateLimitDto> list(String workflowId) {
    if (tenantId == null || tenantId.isBlank()) {
      throw new HatchetArgumentException(
          "tenantId must not be null or blank for rate-limits list (tenant-scoped endpoint)");
    }
    RateLimitListResponse response =
        transport.get(
            "/api/v1/tenants/"
                + HatchetRestTransport.encodeQueryParam(tenantId)
                + "/rate-limits?workflow_id="
                + workflowId,
            RATE_LIMIT_LIST_TYPE_REF);
    return response.rows().stream()
        .map(
            rl ->
                new RateLimitDto(rl.key(), rl.limit().intValue(), Integer.parseInt(rl.duration())))
        .collect(java.util.stream.Collectors.toList());
  }
}
