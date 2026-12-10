/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.event;

public record BroadcastEvent(
    String topic, String payloadJson, String tenantCode, String sourceInstanceId, long timestamp) {}
