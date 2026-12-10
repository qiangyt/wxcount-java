package com.wxcount.hatchet.sdk;

public record WorkerDto(
    String id,
    String name,
    String workflowId,
    Long lastHeartbeatAt,
    Integer activeTasks,
    String status) {}
