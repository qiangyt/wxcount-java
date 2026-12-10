/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import com.wxcount.common.exception.SystemException;

public class EventHubException extends SystemException {

  private static final long serialVersionUID = 1L;

  public EventHubException(EventHubErrorCode errorCode, String message) {
    super(errorCode, message);
  }

  public EventHubException(EventHubErrorCode errorCode, String message, Throwable cause) {
    super(errorCode, message, cause);
  }
}
