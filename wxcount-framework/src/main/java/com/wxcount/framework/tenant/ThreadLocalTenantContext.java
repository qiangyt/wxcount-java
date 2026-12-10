/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant;

public class ThreadLocalTenantContext implements TenantContext {

  private final ThreadLocal<String> currentTenantCode = new ThreadLocal<>();

  @Override
  public String getCurrentTenantCode() {
    String code = currentTenantCode.get();
    if (code == null) {
      throw new TenantContextNotSetException(TenantErrorCode.CONTEXT_NOT_SET);
    }
    return code;
  }

  @Override
  public void setCurrentTenantCode(String tenantCode) {
    if (tenantCode == null || tenantCode.isBlank()) {
      throw new TenantContextNotSetException(TenantErrorCode.CONTEXT_NOT_SET);
    }
    currentTenantCode.set(tenantCode);
  }

  @Override
  public void clear() {
    currentTenantCode.remove();
  }
}
