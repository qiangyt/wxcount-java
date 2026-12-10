/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

public class HatchetUnauthorizedException extends HatchetManagementException {

  private static final long serialVersionUID = 1L;

  public HatchetUnauthorizedException(String message) {
    super(message, 401);
  }
}
