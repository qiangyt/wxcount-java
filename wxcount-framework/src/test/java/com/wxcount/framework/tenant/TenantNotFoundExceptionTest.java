/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant;

import com.wxcount.common.error.ErrorCode;
import com.wxcount.common.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@DisplayName("TenantNotFoundException all constructor branches")
class TenantNotFoundExceptionTest {

  private static ErrorCode code() {
    return TenantErrorCode.TENANT_NOT_FOUND;
  }

  @Test
  @DisplayName("instanceof BusinessException (business-level 4xx semantics)")
  void instanceof_parent() {
    TenantNotFoundException ex = new TenantNotFoundException(TenantErrorCode.TENANT_NOT_FOUND);
    assertInstanceOf(BusinessException.class, ex);
  }

  @Test
  @DisplayName("(String): message passed through, errorCode fixed to TENANT_NOT_FOUND")
  void stringConstructor() {
    var ex = new TenantNotFoundException("tenant t1 not found");

    assertEquals(TenantErrorCode.TENANT_NOT_FOUND.code(), ex.getErrorCode().code());
    assertEquals("tenant t1 not found", ex.getMessage());
    assertNull(ex.getCause());
  }

  @Test
  @DisplayName("(String, Throwable): message + cause passed through")
  void stringWithCauseConstructor() {
    var cause = new RuntimeException("lookup failed");
    var ex = new TenantNotFoundException("tenant t1 not found", cause);

    assertEquals(TenantErrorCode.TENANT_NOT_FOUND.code(), ex.getErrorCode().code());
    assertEquals("tenant t1 not found", ex.getMessage());
    assertSame(cause, ex.getCause());
  }

  @Test
  @DisplayName(
      "(ErrorCode): message falls back to messageKey (i18n translation done by MessageSource)")
  void errorCodeConstructor() {
    var ex = new TenantNotFoundException(code());

    assertSame(code(), ex.getErrorCode());
    assertEquals(code().messageKey(), ex.getMessage());
  }

  @Test
  @DisplayName("(ErrorCode, Object[]): MessageFormat args stored")
  void errorCodeWithArgsConstructor() {
    Object[] args = new Object[] {"t1"};
    var ex = new TenantNotFoundException(code(), args);

    assertSame(code(), ex.getErrorCode());
    assertSame(args, ex.getArgs());
  }

  @Test
  @DisplayName("(ErrorCode, Object[], Throwable): args + cause both stored")
  void errorCodeArgsCauseConstructor() {
    Object[] args = new Object[] {"t1"};
    var cause = new IllegalStateException("routing table empty");
    var ex = new TenantNotFoundException(code(), args, cause);

    assertSame(args, ex.getArgs());
    assertSame(cause, ex.getCause());
  }

  @Test
  @DisplayName("(ErrorCode, String, Throwable): overrideMessage + cause both stored")
  void errorCodeMessageCauseConstructor() {
    var cause = new IllegalStateException("routing table empty");
    var ex = new TenantNotFoundException(code(), "tenant t1 missing", cause);

    assertSame(code(), ex.getErrorCode());
    assertEquals("tenant t1 missing", ex.getMessage());
    assertSame(cause, ex.getCause());
  }

  @Test
  @DisplayName("message constructor: error code / code / httpStatus details pinned")
  void messageConstructor_details() {
    TenantNotFoundException ex = new TenantNotFoundException("tenant wx_tenant missing");
    assertEquals(TenantErrorCode.TENANT_NOT_FOUND, ex.getErrorCode());
    assertEquals("TENANT-5002", ex.getCode());
    assertEquals(404, ex.getHttpStatus());
    assertEquals("tenant wx_tenant missing", ex.getMessage());
  }
}
