package com.wxcount.framework.hatchet.sdk;

public record QueueMetricsDto(
    String queueName,
    Long totalTasks,
    Long inProgressTasks,
    Long queuedTasks,
    Double avgWaitTimeMs) {}
