/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

@FunctionalInterface
public interface CancelLocalRun {

  void cancel(String key);
}
