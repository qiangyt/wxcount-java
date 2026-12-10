package com.wxcount.framework.hatchet.sdk;

public record WorkflowMetricsDto(
    String workflowId,
    Long totalRuns,
    Long completedRuns,
    Long failedRuns,
    Double avgDurationMs,
    Long p95DurationMs) {}
