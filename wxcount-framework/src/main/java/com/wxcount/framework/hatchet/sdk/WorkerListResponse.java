package com.wxcount.framework.hatchet.sdk;

import java.util.List;

public record WorkerListResponse(List<WorkerSummary> rows, PaginationMetadata pagination) {

  public record PaginationMetadata(Integer currentPage, Integer nextPage, Integer totalPages) {}

  public record WorkerSummary(WorkerMetadata metadata, String name, String status) {

    public record WorkerMetadata(String id, String createdAt, String updatedAt) {}
  }
}
