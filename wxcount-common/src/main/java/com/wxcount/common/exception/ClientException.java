/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.ErrorCode;

public class ClientException extends SystemException {

  public ClientException(ErrorCode errorCode, Object[] args) {
    super(errorCode, args);
  }

  public ClientException(ErrorCode errorCode) {
    super(errorCode);
  }

  public ClientException(ErrorCode errorCode, String overrideMessage) {
    super(errorCode, overrideMessage);
  }

  public ClientException(ErrorCode errorCode, Throwable cause) {
    super(errorCode, cause);
  }

  public ClientException(ErrorCode errorCode, String overrideMessage, Throwable cause) {
    super(errorCode, overrideMessage, cause);
  }

  public ClientException(ErrorCode errorCode, Object[] args, Throwable cause) {
    super(errorCode, null, args, cause);
  }

  public ClientException(
      ErrorCode errorCode, String overrideMessage, Object[] args, Throwable cause) {
    super(errorCode, overrideMessage, args, cause);
  }
}
