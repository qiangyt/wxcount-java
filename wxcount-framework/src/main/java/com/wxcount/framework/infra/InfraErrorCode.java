/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra;

import com.wxcount.common.error.ErrorCodeRegistry;
import com.wxcount.common.error.StandardErrorCode;

public enum InfraErrorCode implements StandardErrorCode {
  INVALID_TENANT_ID("INFRA", 4001, "infra.tenant_id.required", 400),

  BUCKET_INIT_FAILED("INFRA", 5001, "infra.minio.bucket_init_failed", 500),

  REDIS_CLIENT_TYPE_MISMATCH("INFRA", 5002, "infra.redis.client_type_mismatch", 500),

  UNSUPPORTED_CONVERT_FORMAT("INFRA", 4002, "infra.convert.unsupported_format", 400),

  ZIP_UNSAFE_ENTRY("INFRA", 4003, "infra.zip.unsafe_entry", 400),

  ZIP_LIMIT_EXCEEDED("INFRA", 4004, "infra.zip.limit_exceeded", 400),

  EMBEDDING_CHUNK_TOO_LARGE("INFRA", 4005, "infra.embedding.chunk_too_large", 400),

  CONVERT_FAILED("INFRA", 5003, "infra.convert.failed", 502),

  EMBEDDING_FAILED("INFRA", 5004, "infra.embedding.failed", 502);

  private final String modulePrefix;
  private final int sequence;
  private final String messageKey;
  private final int httpStatus;

  InfraErrorCode(String modulePrefix, int sequence, String messageKey, int httpStatus) {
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
    for (InfraErrorCode c : values()) {
      ErrorCodeRegistry.register(c);
    }
  }
}
