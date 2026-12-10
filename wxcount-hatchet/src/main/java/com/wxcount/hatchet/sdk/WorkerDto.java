/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

public record WorkerDto(
    String id, String name, String type, String lastHeartbeatAt, String status) {}
