/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public record WorkflowListResponse(List<WorkflowRow> rows, Pagination pagination) {

  public record Pagination(Integer currentPage, Integer nextPage, Integer numPages) {}

  public record WorkflowRow(
      WorkflowRowMetadata metadata,
      String name,
      String description,
      Boolean isPaused,
      String tenantId) {

    public record WorkflowRowMetadata(String id, String createdAt, String updatedAt) {}
  }
}
