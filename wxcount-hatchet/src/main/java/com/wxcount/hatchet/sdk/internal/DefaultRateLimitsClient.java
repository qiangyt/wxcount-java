/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.RateLimitDto;
import com.wxcount.hatchet.sdk.RateLimitListResponse;
import com.wxcount.hatchet.sdk.RateLimitsClient;
import java.util.List;
import java.util.stream.Collectors;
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
  public List<RateLimitDto> list() {

    HatchetRestTransport.requireTenantId(tenantId, "rate-limits list");
    RateLimitListResponse response =
        transport.get(
            "/api/v1/tenants/" + HatchetRestTransport.encodeQueryParam(tenantId) + "/rate-limits",
            RATE_LIMIT_LIST_TYPE_REF);

    return response.rows() == null
        ? List.of()
        : response.rows().stream()
            .map(
                rl -> {
                  if (rl.limitValue() == null) {
                    throw new HatchetStateException(
                        "engine returned rate limit with null limitValue for key=" + rl.key());
                  }
                  return new RateLimitDto(
                      rl.key(),
                      rl.limitValue().intValue(),
                      (int) HatchetDurations.parseSeconds(rl.window()));
                })
            .collect(Collectors.toList());
  }
}
