/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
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
