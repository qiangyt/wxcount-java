/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk.internal;

@FunctionalInterface
public interface RequestEvict {

  void request(String key, DurableRunRecord record);
}
