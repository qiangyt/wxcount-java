/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.hatchet.sdk.internal.HatchetDurations;
import java.util.List;

public record RateLimitListResponse(List<RateLimit> rows, PaginationMetadata pagination) {

  public record PaginationMetadata(Integer currentPage, Integer nextPage, Integer numPages) {}

  public record RateLimit(
      String key, String tenantId, Long limitValue, Long value, String window, String lastRefill) {}
}
