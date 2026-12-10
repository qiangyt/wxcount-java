/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.flyway;

import com.wxcount.common.exception.SystemException;
import com.wxcount.framework.tenant.TenantErrorCode;

public class TenantMigrationException extends SystemException {

  private static final long serialVersionUID = 1L;

  public TenantMigrationException(String message) {
    super(TenantErrorCode.CONTEXT_NOT_SET, message);
  }

  public TenantMigrationException(String message, Throwable cause) {
    super(TenantErrorCode.CONTEXT_NOT_SET, message, cause);
  }
}
