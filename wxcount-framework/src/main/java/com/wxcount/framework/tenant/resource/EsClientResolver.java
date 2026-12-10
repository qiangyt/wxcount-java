/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.resource;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.framework.tenant.TenantCodePattern;
import com.wxcount.framework.tenant.TenantContext;
import com.wxcount.framework.tenant.TenantErrorCode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
    prefix = "wxcount.tenant.routing",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
public class EsClientResolver {

  private final TenantContext tenantContext;

  public EsClientResolver(TenantContext tenantContext) {
    this.tenantContext = tenantContext;
  }

  public String resolveIndexName(String logicalIndex) {
    return resolveIndexName(tenantContext.getCurrentTenantCode(), logicalIndex);
  }

  public String resolveIndexName(String tenantCode, String logicalIndex) {
    validateLogical(logicalIndex);
    if (!TenantCodePattern.matchesCode(tenantCode)) {
      throw new BadRequestException(
          TenantErrorCode.INVALID_CODE_FORMAT, "Invalid tenantCode format: " + tenantCode);
    }
    return "tenant_" + tenantCode + "_" + logicalIndex;
  }

  private static void validateLogical(String logicalIndex) {
    if (!TenantCodePattern.matchesLogicalIndex(logicalIndex)) {
      throw new BadRequestException(
          TenantErrorCode.INVALID_LOGICAL_INDEX, "Invalid logicalIndex format: " + logicalIndex);
    }
  }
}
