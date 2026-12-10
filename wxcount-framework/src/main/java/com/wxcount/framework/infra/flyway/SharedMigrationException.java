/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.flyway;

import com.wxcount.common.exception.SystemException;
import com.wxcount.framework.tenant.TenantErrorCode;
import com.wxcount.framework.tenant.routing.SharedDataSourceConfig;

public class SharedMigrationException extends SystemException {

  private static final long serialVersionUID = 1L;

  public SharedMigrationException(String message) {
    super(TenantErrorCode.CONTEXT_NOT_SET, message);
  }

  public SharedMigrationException(String message, Throwable cause) {
    super(TenantErrorCode.CONTEXT_NOT_SET, message, cause);
  }
}
