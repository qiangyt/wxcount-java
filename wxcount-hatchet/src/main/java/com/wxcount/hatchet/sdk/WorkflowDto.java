/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public record WorkflowDto(
    String id, String name, String version, Long createdAt, Long updatedAt, Boolean isActive) {}
