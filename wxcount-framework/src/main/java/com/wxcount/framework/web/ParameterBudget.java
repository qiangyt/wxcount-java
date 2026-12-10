/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

final class ParameterBudget {

  private final int maximum;
  private int consumed;

  ParameterBudget(int maximum) {
    if (maximum < 0) {
      throw new RequestParameterException("maximum must not be negative");
    }
    this.maximum = maximum;
  }

  void consume() {
    consumed++;
    if (consumed > maximum) {
      throw new RequestParameterException(
          "Request parameter count exceeds the " + maximum + " limit");
    }
  }
}
