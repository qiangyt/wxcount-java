/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public record CelDebugResultDto(
    Boolean success, String value, String errorMessage, String evaluatedExpression) {}
