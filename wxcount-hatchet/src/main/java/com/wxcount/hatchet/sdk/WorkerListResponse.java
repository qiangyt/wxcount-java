/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public record WorkerListResponse(List<WorkerSummary> rows, PaginationMetadata pagination) {

  public record PaginationMetadata(Integer currentPage, Integer nextPage, Integer numPages) {}

  public record WorkerSummary(
      WorkerMetadata metadata, String name, String type, String lastHeartbeatAt, String status) {

    public record WorkerMetadata(String id, String createdAt, String updatedAt) {}
  }
}
