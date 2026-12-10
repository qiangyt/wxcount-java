/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.event;

@FunctionalInterface
public interface BroadcastEventListener {

  void onEvent(BroadcastEvent event);
}
