/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

public class HatchetUnauthorizedException extends HatchetManagementException {

  private static final long serialVersionUID = 1L;

  public HatchetUnauthorizedException(String message) {
    super(message, 401);
  }
}
