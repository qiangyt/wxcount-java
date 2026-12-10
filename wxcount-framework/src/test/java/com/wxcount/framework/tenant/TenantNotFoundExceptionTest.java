/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.tenant;

import com.wxcount.common.error.ErrorCode;
import com.wxcount.common.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@DisplayName("TenantNotFoundException 构造器全分支")
class TenantNotFoundExceptionTest {

  private static ErrorCode code() {
    return TenantErrorCode.TENANT_NOT_FOUND;
  }

  @Test
  @DisplayName("6 constructor signatures are available")
  void sixConstructors_available() {
    String message = "tenant not found";
    RuntimeException cause = new RuntimeException("cause");
    Object[] args = {"wx_tenant"};

    new TenantNotFoundException(message);
    new TenantNotFoundException(message, cause);
    new TenantNotFoundException(code());
    new TenantNotFoundException(code(), args);
    new TenantNotFoundException(code(), args, cause);
    new TenantNotFoundException(code(), message, cause);
  }

  @Test
  @DisplayName("instanceof BusinessException（业务级 4xx 语义）")
  void instanceof_parent() {
    TenantNotFoundException ex = new TenantNotFoundException(TenantErrorCode.TENANT_NOT_FOUND);
    assertInstanceOf(BusinessException.class, ex);
  }

  @Test
  @DisplayName("(String)：message 透传，errorCode 固定 TENANT_NOT_FOUND")
  void stringConstructor() {
    var ex = new TenantNotFoundException("tenant t1 not found");

    assertEquals(TenantErrorCode.TENANT_NOT_FOUND.code(), ex.getErrorCode().code());
    assertEquals("tenant t1 not found", ex.getMessage());
    assertNull(ex.getCause());
  }

  @Test
  @DisplayName("(String, Throwable)：message + cause 透传")
  void stringWithCauseConstructor() {
    var cause = new RuntimeException("lookup failed");
    var ex = new TenantNotFoundException("tenant t1 not found", cause);

    assertEquals(TenantErrorCode.TENANT_NOT_FOUND.code(), ex.getErrorCode().code());
    assertEquals("tenant t1 not found", ex.getMessage());
    assertSame(cause, ex.getCause());
  }

  @Test
  @DisplayName("(ErrorCode)：message 回落 messageKey（i18n 由 MessageSource 翻译）")
  void errorCodeConstructor() {
    var ex = new TenantNotFoundException(code());

    assertSame(code(), ex.getErrorCode());
    assertEquals(code().messageKey(), ex.getMessage());
  }

  @Test
  @DisplayName("(ErrorCode, Object[])：MessageFormat 参数存储")
  void errorCodeWithArgsConstructor() {
    Object[] args = new Object[] {"t1"};
    var ex = new TenantNotFoundException(code(), args);

    assertSame(code(), ex.getErrorCode());
    assertSame(args, ex.getArgs());
  }

  @Test
  @DisplayName("(ErrorCode, Object[], Throwable)：参数 + cause 全存储")
  void errorCodeArgsCauseConstructor() {
    Object[] args = new Object[] {"t1"};
    var cause = new IllegalStateException("routing table empty");
    var ex = new TenantNotFoundException(code(), args, cause);

    assertSame(args, ex.getArgs());
    assertSame(cause, ex.getCause());
  }

  @Test
  @DisplayName("(ErrorCode, String, Throwable)：overrideMessage + cause 全存储")
  void errorCodeMessageCauseConstructor() {
    var cause = new IllegalStateException("routing table empty");
    var ex = new TenantNotFoundException(code(), "tenant t1 missing", cause);

    assertSame(code(), ex.getErrorCode());
    assertEquals("tenant t1 missing", ex.getMessage());
    assertSame(cause, ex.getCause());
  }

  @Test
  @DisplayName("message 构造器：错误码 / code / httpStatus 细节钉")
  void messageConstructor_details() {
    TenantNotFoundException ex = new TenantNotFoundException("tenant wx_tenant missing");
    assertEquals(TenantErrorCode.TENANT_NOT_FOUND, ex.getErrorCode());
    assertEquals("TENANT-5002", ex.getCode());
    assertEquals(404, ex.getHttpStatus());
    assertEquals("tenant wx_tenant missing", ex.getMessage());
  }
}
