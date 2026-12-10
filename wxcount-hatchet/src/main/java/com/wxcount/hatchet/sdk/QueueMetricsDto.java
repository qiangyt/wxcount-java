/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public record QueueMetricsDto(
    String queueName,
    Long totalTasks,
    Long inProgressTasks,
    Long queuedTasks,
    Double avgWaitTimeMs) {}
