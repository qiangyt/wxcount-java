/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event;

import com.wxcount.common.error.ErrorCodeRegistry;
import com.wxcount.common.error.StandardErrorCode;

public enum EventBroadcastErrorCode implements StandardErrorCode {
  MESSAGE_SERIALIZE_FAILED("EVENT", 5001, "event.broadcast.message_serialize_failed", 500),
  MESSAGE_DESERIALIZE_FAILED("EVENT", 5002, "event.broadcast.message_deserialize_failed", 500);

  private final String modulePrefix;
  private final int sequence;
  private final String messageKey;
  private final int httpStatus;

  EventBroadcastErrorCode(String modulePrefix, int sequence, String messageKey, int httpStatus) {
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
    for (EventBroadcastErrorCode c : values()) {
      ErrorCodeRegistry.register(c);
    }
  }
}
