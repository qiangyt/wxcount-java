/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.Map;

public record CelDebugRequestOpts(
    String expression,
    Map<String, Object> input,
    Map<String, Object> filterPayload,
    Map<String, String> additionalMetadata) {}
