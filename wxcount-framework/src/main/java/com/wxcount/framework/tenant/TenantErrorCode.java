/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant;

import com.wxcount.common.error.ErrorCodeRegistry;
import com.wxcount.common.error.StandardErrorCode;

public enum TenantErrorCode implements StandardErrorCode {
  CONTEXT_NOT_SET("TENANT", 5001, "tenant.context.not_set", 500),
  TENANT_NOT_FOUND("TENANT", 5002, "tenant.not_found", 404),
  INVALID_CODE_FORMAT("TENANT", 5003, "tenant.invalid_code_format", 400),
  INVALID_LOGICAL_INDEX("TENANT", 5004, "tenant.invalid_logical_index", 400),
  INVALID_SCHEMA_IDENTIFIER("TENANT", 5005, "tenant.invalid_schema_identifier", 400),
  DATASOURCE_NOT_READY("TENANT", 5006, "tenant.datasource_not_ready", 500),
  SHARED_DS_UNWRAP_FAILED("TENANT", 5007, "tenant.shared_ds_unwrap_failed", 500),
  TENANT_CODE_REQUIRED("TENANT", 5008, "tenant.tenant_code_required", 400),
  DB_SCHEMA_REQUIRED("TENANT", 5009, "tenant.db_schema_required", 400),
  CONTEXT_INVALID("TENANT", 5010, "tenant.context_invalid", 400),
  REQUEST_MISSING("TENANT", 5011, "tenant.request_missing", 400),
  HATCHET_KEY_INVALID("TENANT", 5012, "tenant.hatchet_key_invalid", 500);

  private final String modulePrefix;
  private final int sequence;
  private final String messageKey;
  private final int httpStatus;

  TenantErrorCode(String modulePrefix, int sequence, String messageKey, int httpStatus) {
    this.modulePrefix = modulePrefix;
    this.sequence = sequence;
    this.messageKey = messageKey;
    this.httpStatus = httpStatus;
  }

  @Override
  public String modulePrefix() {
    return modulePrefix;
  }

  @Override
  public int sequence() {
    return sequence;
  }

  @Override
  public String messageKey() {
    return messageKey;
  }

  @Override
  public int httpStatus() {
    return httpStatus;
  }

  static {
    for (TenantErrorCode c : values()) {
      ErrorCodeRegistry.register(c);
    }
  }
}
