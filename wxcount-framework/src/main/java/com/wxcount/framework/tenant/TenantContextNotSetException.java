/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant;

import com.wxcount.common.error.ErrorCode;
import com.wxcount.common.exception.SystemException;

public class TenantContextNotSetException extends SystemException {

  private static final long serialVersionUID = 1L;

  public TenantContextNotSetException(String message) {
    super(TenantErrorCode.CONTEXT_NOT_SET, message);
  }

  public TenantContextNotSetException(String message, Throwable cause) {
    super(TenantErrorCode.CONTEXT_NOT_SET, message, cause);
  }

  public TenantContextNotSetException(ErrorCode errorCode) {
    super(errorCode);
  }

  public TenantContextNotSetException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public TenantContextNotSetException(ErrorCode errorCode, String message, Throwable cause) {
    super(errorCode, message, cause);
  }
}
