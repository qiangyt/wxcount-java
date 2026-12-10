/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event;

@FunctionalInterface
public interface BroadcastEventListener {

  void onEvent(BroadcastEvent event);
}
