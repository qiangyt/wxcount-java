package com.wxcount.framework.hatchet.sdk;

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
