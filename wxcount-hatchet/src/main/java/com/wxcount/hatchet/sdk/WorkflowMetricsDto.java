/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public record WorkflowMetricsDto(
    String workflowId,
    Long totalRuns,
    Long completedRuns,
    Long failedRuns,
    Double avgDurationMs,
    Long p95DurationMs) {}
