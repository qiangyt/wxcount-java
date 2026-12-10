/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public record WorkerDto(
    String id,
    String name,
    String workflowId,
    Long lastHeartbeatAt,
    Integer activeTasks,
    String status) {}
