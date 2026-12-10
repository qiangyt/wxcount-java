/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public record CelDebugResultDto(
    Boolean success, String value, String errorMessage, String evaluatedExpression) {}
