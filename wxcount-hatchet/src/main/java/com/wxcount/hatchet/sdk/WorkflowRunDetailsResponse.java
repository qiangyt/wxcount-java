/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

public record WorkflowRunDetailsResponse(WorkflowRunDetail run) {

  public record WorkflowRunDetail(
      RunMeta metadata,
      String status,
      String workflowId,
      String displayName,
      java.util.Map<String, Object> input,
      java.util.Map<String, Object> output,
      String errorMessage,
      String parentTaskExternalId) {

    public record RunMeta(String id) {}
  }
}
