/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

public record TenantDto(String id, String name, Long createdAt, Long updatedAt, Boolean isActive) {}
