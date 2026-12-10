/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import com.wxcount.common.error.ErrorCodeRegistry;
import com.wxcount.common.error.StandardErrorCode;

public enum EventHubErrorCode implements StandardErrorCode {

  EVENT_CHAIN_TOO_DEEP("EVENT", 5003, "event.chain.too_deep", 500),

  EVENT_HANDLER_ERROR("EVENT", 5004, "event.handler_error", 500),

  EVENT_NOT_IMPLEMENTED("EVENT", 5005, "event.not_implemented", 500);

  private final String modulePrefix;
  private final int sequence;
  private final String messageKey;
  private final int httpStatus;

  EventHubErrorCode(String modulePrefix, int sequence, String messageKey, int httpStatus) {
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
    for (EventHubErrorCode c : values()) {
      ErrorCodeRegistry.register(c);
    }
  }
}
