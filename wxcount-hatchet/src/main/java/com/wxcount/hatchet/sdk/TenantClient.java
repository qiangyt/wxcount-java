/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public interface TenantClient {

  TenantDto get(String tenantId);
}
