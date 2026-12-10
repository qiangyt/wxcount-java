/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public record RateLimitListResponse(List<RateLimitSummary> rows, PaginationMetadata pagination) {

  public record PaginationMetadata(Integer currentPage, Integer nextPage, Integer totalPages) {}

  public record RateLimitSummary(String key, Long limit, String duration) {}
}
