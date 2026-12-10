/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.tenant;

public interface TenantContext {

  String getCurrentTenantCode();

  void setCurrentTenantCode(String tenantCode);

  void clear();
}
