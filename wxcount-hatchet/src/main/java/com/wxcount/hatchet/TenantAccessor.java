/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import java.util.List;
import java.util.Optional;

public interface TenantAccessor {

  List<TenantInfo> findActiveTenants();

  Optional<TenantInfo> findByCode(String code);

  void updateHatchetCredentials(String code, String hatchetTenantId, String hatchetToken);

  record TenantInfo(
      String code, String name, String status, String hatchetTenantId, String hatchetToken) {}
}
