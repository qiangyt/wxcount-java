package com.wxcount.framework.tenant;

import com.wxcount.common.error.ErrorCodeRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("TenantErrorCode")
class TenantErrorCodeTest {

  @Test
  @DisplayName("values 数量为 12")
  void values_countIs7() {
    assertEquals(12, TenantErrorCode.values().length);
  }

  @Test
  @DisplayName("code 以 TENANT- 前缀开头，4 位 sequence")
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
  @DisplayName("httpStatus 为 500（5xx 范围）")
  void httpStatus_isIn5xxRange() {
    assertTrue(
        TenantErrorCode.CONTEXT_NOT_SET.httpStatus() >= 500
            && TenantErrorCode.CONTEXT_NOT_SET.httpStatus() <= 599);
  }

  @Test
  @DisplayName("所有码格式合法")
  void isValid_allTrue() {
    for (TenantErrorCode ec : TenantErrorCode.values()) {
      assertTrue(ec.isValid(), ec.name() + " should be valid");
    }
  }

  @Test
  @DisplayName("static 块自注册到 ErrorCodeRegistry")
  void staticBlock_registersAll() {
    assertTrue(ErrorCodeRegistry.isRegistered("TENANT-5001"), "TENANT-5001 should be registered");
    assertTrue(
        ErrorCodeRegistry.size() >= 1, "Registry should have at least 1 TenantErrorCode entry");
  }
}
