/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

public record WorkflowDto(
    String id, String name, String description, Boolean isPaused, String tenantId) {}
