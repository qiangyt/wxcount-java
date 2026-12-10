/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public record TaskRunDetailsDto(
    String taskExternalId, String readableId, HatchetRunStatus status, boolean evicted) {}
