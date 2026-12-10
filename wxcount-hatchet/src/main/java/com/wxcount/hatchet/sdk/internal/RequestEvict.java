/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetRpcException;

@FunctionalInterface
public interface RequestEvict {

  void request(String key, DurableRunRecord record);
}
