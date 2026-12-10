/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;
import java.util.Map;

public record WorkflowRunListResponse(
    List<WorkflowRunSummary> rows, PaginationMetadata pagination) {

  public record PaginationMetadata(Integer currentPage, Integer nextPage, Integer numPages) {}

  public record WorkflowRunSummary(
      RunMetadata metadata,
      String status,
      String workflowId,
      String workflowName,
      Map<String, Object> input,
      Map<String, Object> output,
      String errorMessage,
      String startedAt,
      String finishedAt) {

    public record RunMetadata(String id, String createdAt, String updatedAt) {}
  }
}
