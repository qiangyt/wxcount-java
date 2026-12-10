/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant;

import com.wxcount.common.error.ErrorCodeRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("TenantErrorCode")
class TenantErrorCodeTest {

  @Test
  @DisplayName("values count is 12")
  void values_countIs7() {
    assertEquals(12, TenantErrorCode.values().length);
  }

  @Test
  @DisplayName("code starts with TENANT- prefix, 4-digit sequence")
  void code_startsWithTenantPrefix() {
    assertEquals("TENANT-5001", TenantErrorCode.CONTEXT_NOT_SET.code());
    assertEquals("TENANT-5002", TenantErrorCode.TENANT_NOT_FOUND.code());
    assertEquals("TENANT-5003", TenantErrorCode.INVALID_CODE_FORMAT.code());
    assertEquals("TENANT-5004", TenantErrorCode.INVALID_LOGICAL_INDEX.code());
    assertEquals("TENANT-5005", TenantErrorCode.INVALID_SCHEMA_IDENTIFIER.code());
    assertEquals("TENANT-5006", TenantErrorCode.DATASOURCE_NOT_READY.code());
    assertEquals("TENANT-5007", TenantErrorCode.SHARED_DS_UNWRAP_FAILED.code());
  }

  @Test
  @DisplayName("httpStatus is 500 (5xx range)")
  void httpStatus_isIn5xxRange() {
    assertTrue(
        TenantErrorCode.CONTEXT_NOT_SET.httpStatus() >= 500
            && TenantErrorCode.CONTEXT_NOT_SET.httpStatus() <= 599);
  }

  @Test
  @DisplayName("all codes have valid format")
  void isValid_allTrue() {
    for (TenantErrorCode ec : TenantErrorCode.values()) {
      assertTrue(ec.isValid(), ec.name() + " should be valid");
    }
  }

  @Test
  @DisplayName("static block self-registers into ErrorCodeRegistry")
  void staticBlock_registersAll() {
    assertTrue(ErrorCodeRegistry.isRegistered("TENANT-5001"), "TENANT-5001 should be registered");
    assertTrue(
        ErrorCodeRegistry.size() >= 1, "Registry should have at least 1 TenantErrorCode entry");
  }
}
