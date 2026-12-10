/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.internal.DurableEvictionManager;

@SuppressWarnings(
    "PMD.UnnecessaryImport")
public interface DurableWaitHook {

  void onWaitStart(String taskId, int invocationCount, String waitKind, String resourceId);

  void onWaitEnd(String taskId, int invocationCount);

  @SuppressWarnings("PMD.UncommentedEmptyMethodBody")
  default void onServerEvict(String taskId, int invocationCount) {

  }
}
