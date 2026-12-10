/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant;

import com.wxcount.common.error.ErrorCode;
import com.wxcount.common.exception.BusinessException;

public class TenantNotFoundException extends BusinessException {

  private static final long serialVersionUID = 1L;

  public TenantNotFoundException(String message) {
    super(TenantErrorCode.TENANT_NOT_FOUND, message);
  }

  public TenantNotFoundException(String message, Throwable cause) {
    super(TenantErrorCode.TENANT_NOT_FOUND, message, cause);
  }

  public TenantNotFoundException(ErrorCode errorCode) {
    super(errorCode);
  }

  public TenantNotFoundException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public TenantNotFoundException(ErrorCode errorCode, Object[] args, Throwable cause) {
    super(errorCode, (String) null, args, cause);
  }

  public TenantNotFoundException(ErrorCode errorCode, String message, Throwable cause) {
    super(errorCode, message, cause);
  }
}
