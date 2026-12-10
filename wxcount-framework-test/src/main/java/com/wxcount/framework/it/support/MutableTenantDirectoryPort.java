/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.it.support;

import com.wxcount.framework.tenant.routing.TenantDirectoryPort;
import java.util.ArrayList;
import java.util.List;

public final class MutableTenantDirectoryPort implements TenantDirectoryPort {

  private final List<TenantDirectoryPort.RoutableTenant> tenants = new ArrayList<>();

  public void set(List<TenantDirectoryPort.RoutableTenant> tenants) {
    this.tenants.clear();
    this.tenants.addAll(tenants);
  }

  public void add(String code, String dbSchema) {
    remove(code);
    this.tenants.add(new TenantDirectoryPort.RoutableTenant(code, dbSchema));
  }

  public void remove(String code) {
    this.tenants.removeIf(t -> code.equals(t.code()));
  }

  @Override
  public List<TenantDirectoryPort.RoutableTenant> listRoutableTenants() {
    return List.copyOf(tenants);
  }
}
