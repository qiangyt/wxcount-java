/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.page;

import java.util.List;

public record PageResult<T>(
    List<T> content,
    int page,
    int size,
    long totalElements,
    int totalPages,
    boolean hasNext,
    boolean hasPrevious) {

  public PageResult(List<T> content, int page, int size, long totalElements) {
    this(
        content,
        page,
        size,
        totalElements,
        (int) Math.ceil((double) totalElements / size),
        (long) page * size < totalElements,
        page > 1);
  }

  public static <T> PageResult<T> empty(int page, int size) {
    return new PageResult<>(List.of(), page, size, 0);
  }

  public static <T> PageResult<T> fromSpringPage(
      List<T> content, int springPage, int size, long totalElements) {
    return new PageResult<>(content, springPage + 1, size, totalElements);
  }
}
