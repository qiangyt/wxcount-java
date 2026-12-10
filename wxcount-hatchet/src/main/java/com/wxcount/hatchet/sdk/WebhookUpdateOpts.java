/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.Map;

public record WebhookUpdateOpts(
    String eventKeyExpression,
    String scopeExpression,
    Map<String, Object> staticPayload,
    Boolean returnEventAsResponsePayload) {}
