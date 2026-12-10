/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk.internal;

@FunctionalInterface
public interface CancelLocalRun {

  void cancel(String key);
}
