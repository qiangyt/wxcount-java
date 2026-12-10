/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.error.ErrorCode;
import com.wxcount.common.error.ErrorCodeRegistry;
import com.wxcount.common.error.StandardErrorCode;

public enum IjsonrpcErrorCode implements StandardErrorCode {

  CONNECTION_FAILED(6001, "ijsonrpc.connection_failed", 503),

  INVOKE_TIMEOUT(6002, "ijsonrpc.invoke_timeout", 504),

  PEER_ERROR(6003, "ijsonrpc.peer_error", 500),

  UNKNOWN_METHOD(6004, "ijsonrpc.unknown_method", 500),

  NO_CONNECTION(6005, "ijsonrpc.no_connection", 503),

  PROTOCOL_VIOLATION(6006, "ijsonrpc.protocol_violation", 500);

  private final int sequence;
  private final String messageKey;
  private final int httpStatus;

  IjsonrpcErrorCode(int sequence, String messageKey, int httpStatus) {
    this.sequence = sequence;
    this.messageKey = messageKey;
    this.httpStatus = httpStatus;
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

  @Override
  public String modulePrefix() {
    return "IJRPC";
  }

  static {
    for (ErrorCode c : values()) {
      ErrorCodeRegistry.register(c);
    }
  }
}
