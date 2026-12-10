/*
 * Copyright (c) 2026 Yiting Qiang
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
