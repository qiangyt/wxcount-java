/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.Map;

public record ScheduleDto(
    Metadata metadata,
    String tenantId,
    String workflowVersionId,
    String workflowId,
    String workflowName,
    String triggerAt,
    Map<String, Object> input,
    Map<String, String> additionalMetadata,
    String workflowRunCreatedAt,
    String workflowRunName,
    String workflowRunStatus,
    String workflowRunId,
    String method,
    Integer priority) {

  public record Metadata(String id, String createdAt, String updatedAt) {}

  public String id() {
    return metadata == null ? null : metadata.id();
  }
}
