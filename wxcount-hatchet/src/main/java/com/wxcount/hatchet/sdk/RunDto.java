/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

public record RunDto(
    String id,
    String workflowId,
    String parentId,
    HatchetRunStatus status,
    String input,
    String output,
    String error,
    Long startedAt,
    Long completedAt,
    Integer priority) {}
