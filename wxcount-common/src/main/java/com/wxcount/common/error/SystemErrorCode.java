/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.error;

public enum SystemErrorCode implements StandardErrorCode {
  INTERNAL_ERROR(3001, "sys.internal_error", 500),
  SERVICE_UNAVAILABLE(3002, "sys.service_unavailable", 503),
  CONFIGURATION_ERROR(3003, "sys.config_error", 500),
  JSON_PARSE_ERROR(3004, "sys.json_parse_error", 500),
  JSON_SERIALIZE_ERROR(3005, "sys.json_serialize_error", 500),
  RESOURCE_NOT_FOUND(3006, "sys.resource_not_found", 404),
  INVALID_ARGUMENT(3007, "sys.invalid_argument", 400),
  IO_ERROR(3008, "sys.io_error", 500),
  ILLEGAL_STATE(3009, "sys.illegal_state", 500),
  CLIENT_IO_ERROR(3010, "sys.client_io_error", 500),
  CONCURRENT_MODIFICATION(3011, "sys.concurrent_modification", 409);

  private final int sequence;
  private final String messageKey;
  private final int httpStatus;

  SystemErrorCode(int sequence, String messageKey, int httpStatus) {
    this.sequence = sequence;
    this.messageKey = messageKey;
    this.httpStatus = httpStatus;
  }

  @Override
  public String messageKey() {
    return messageKey;
  }

  @Override
  public int httpStatus() {
    return httpStatus;
  }

  @Override
  public String modulePrefix() {
    return "SYS";
  }

  @Override
  public int sequence() {
    return sequence;
  }

  static {
    for (ErrorCode c : values()) {
      ErrorCodeRegistry.register(c);
    }
  }
}
