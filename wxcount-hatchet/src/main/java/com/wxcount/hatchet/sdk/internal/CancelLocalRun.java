/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

@FunctionalInterface
public interface CancelLocalRun {

  void cancel(String key);
}
