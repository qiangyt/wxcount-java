/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

public record TaskRunDetailsDto(
    String taskExternalId, String readableId, HatchetRunStatus status, boolean evicted) {}
