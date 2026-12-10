/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

public record LogDto(
    String createdAt,
    String message,
    String taskExternalId,
    String taskDisplayName,
    Integer retryCount,
    Integer attempt,
    LogListOpts.LogLevel level) {}
