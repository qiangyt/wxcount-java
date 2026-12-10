/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public record WorkerListResponse(List<WorkerSummary> rows, PaginationMetadata pagination) {

  public record PaginationMetadata(Integer currentPage, Integer nextPage, Integer totalPages) {}

  public record WorkerSummary(WorkerMetadata metadata, String name, String status) {

    public record WorkerMetadata(String id, String createdAt, String updatedAt) {}
  }
}
