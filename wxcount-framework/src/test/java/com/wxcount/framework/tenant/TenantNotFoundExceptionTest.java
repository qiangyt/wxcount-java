/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.tenant;

import com.wxcount.common.error.ErrorCode;
import com.wxcount.common.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("TenantNotFoundException 404（TENANT/5002）")
class TenantNotFoundExceptionTest {

  @Test
  @DisplayName("6 constructor signatures are available")
  void sixConstructors_available() {
    String message = "tenant not found";
    RuntimeException cause = new RuntimeException("cause");
    Object[] args = {"wx_tenant"};
    ErrorCode code = TenantErrorCode.TENANT_NOT_FOUND;

    new TenantNotFoundException(message);
    new TenantNotFoundException(message, cause);
    new TenantNotFoundException(code);
    new TenantNotFoundException(code, args);
    new TenantNotFoundException(code, args, cause);
    new TenantNotFoundException(code, message, cause);
  }

  @Test
  @DisplayName("instanceof BusinessException（业务级 4xx 语义）")
  void instanceof_parent() {
    TenantNotFoundException ex = new TenantNotFoundException(TenantErrorCode.TENANT_NOT_FOUND);
    assertInstanceOf(BusinessException.class, ex);
  }

  @Test
  @DisplayName("message 构造器：错误码与消息委托")
  void messageConstructor_delegates() {
    TenantNotFoundException ex = new TenantNotFoundException("tenant wx_tenant missing");
    assertEquals(TenantErrorCode.TENANT_NOT_FOUND, ex.getErrorCode());
    assertEquals("TENANT-5002", ex.getCode());
    assertEquals(404, ex.getHttpStatus());
    assertEquals("tenant wx_tenant missing", ex.getMessage());
  }

  @Test
  @DisplayName("ErrorCode 构造器族：args 与 cause 透传")
  void errorCodeConstructors_delegate() {
    Object[] args = {"wx_tenant"};
    RuntimeException cause = new RuntimeException("root");

    TenantNotFoundException withCode =
        new TenantNotFoundException(TenantErrorCode.TENANT_NOT_FOUND);
    assertEquals(TenantErrorCode.TENANT_NOT_FOUND, withCode.getErrorCode());
    assertEquals(404, withCode.getHttpStatus());

    TenantNotFoundException withArgs =
        new TenantNotFoundException(TenantErrorCode.TENANT_NOT_FOUND, args);
    assertArrayEquals(args, withArgs.getArgs());

    TenantNotFoundException withArgsCause =
        new TenantNotFoundException(TenantErrorCode.TENANT_NOT_FOUND, args, cause);
    assertArrayEquals(args, withArgsCause.getArgs());
    assertSame(cause, withArgsCause.getCause());

    TenantNotFoundException withMessageCause =
        new TenantNotFoundException(TenantErrorCode.TENANT_NOT_FOUND, "override", cause);
    assertEquals("override", withMessageCause.getMessage());
    assertSame(cause, withMessageCause.getCause());
  }
}
