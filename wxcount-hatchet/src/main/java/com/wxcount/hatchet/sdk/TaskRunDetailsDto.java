/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public record TaskRunDetailsDto(
    String taskExternalId, String readableId, HatchetRunStatus status, boolean evicted) {}
