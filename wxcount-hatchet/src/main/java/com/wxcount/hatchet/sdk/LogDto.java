/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public record LogDto(
    String id, String runId, String action, String actor, String message, Long createdAt) {}
