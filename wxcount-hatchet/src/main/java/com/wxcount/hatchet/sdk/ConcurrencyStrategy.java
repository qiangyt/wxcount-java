/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

public enum ConcurrencyStrategy {

  CANCEL_IN_PROGRESS,

  GROUP_ROUND_ROBIN,

  CANCEL_NEWEST
}
