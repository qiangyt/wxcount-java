/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.easydoc;

public class EasyDocException extends RuntimeException {

  public EasyDocException(String message) {
    super(message);
  }

  public EasyDocException(String message, Throwable cause) {
    super(message, cause);
  }

  public boolean isPermanent() {
    return false;
  }
}
