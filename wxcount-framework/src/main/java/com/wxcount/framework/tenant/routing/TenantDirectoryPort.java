/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.tenant.routing;

import java.util.List;

public interface TenantDirectoryPort {

  List<RoutableTenant> listRoutableTenants();

  record RoutableTenant(String code, String dbSchema) {}
}
