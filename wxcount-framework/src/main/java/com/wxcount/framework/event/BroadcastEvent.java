/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event;

public record BroadcastEvent(
    String topic, String payloadJson, String tenantCode, String sourceInstanceId, long timestamp) {}
