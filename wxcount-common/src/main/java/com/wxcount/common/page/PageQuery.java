/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.page;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Locale;

public record PageQuery(
    @Min(1) int page, @Min(1) @Max(100) int size, String sortBy, String sortOrder) {

  public PageQuery() {
    this(1, 20, null, null);
  }

  public PageQuery(int page, int size) {
    this(page, size, null, null);
  }

  public int toSpringPage() {
    return Math.max(0, page - 1);
  }

  public String getSortByOrDefault() {
    return sortBy != null && !sortBy.isBlank() ? sortBy : "id";
  }

  public String getSortOrderOrDefault() {
    return sortOrder != null && !sortOrder.isBlank()
        ? sortOrder.toLowerCase(Locale.ENGLISH)
        : "asc";
  }
}
