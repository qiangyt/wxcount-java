/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.event;

@FunctionalInterface
public interface BroadcastEventListener {

  void onEvent(BroadcastEvent event);
}
