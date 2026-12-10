/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.Map;

public record FilterDto(
    Metadata metadata,
    String tenantId,
    String workflowId,
    String scope,
    String expression,
    Map<String, Object> payload,
    Boolean isDeclarative) {

  public record Metadata(String id, String createdAt, String updatedAt) {}

  public String id() {
    return metadata == null ? null : metadata.id();
  }
}
