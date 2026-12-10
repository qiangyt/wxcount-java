/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.Map;

public record WebhookUpdateOpts(
    String eventKeyExpression,
    String scopeExpression,
    Map<String, Object> staticPayload,
    Boolean returnEventAsResponsePayload) {}
