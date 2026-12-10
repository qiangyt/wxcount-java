/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public record RateLimitListResponse(List<RateLimit> rows, PaginationMetadata pagination) {

  public record PaginationMetadata(Integer currentPage, Integer nextPage, Integer numPages) {}

  public record RateLimit(
      String key, String tenantId, Long limitValue, Long value, String window, String lastRefill) {}
}
