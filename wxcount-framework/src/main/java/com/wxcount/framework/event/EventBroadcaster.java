/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event;

public interface EventBroadcaster {

  void publish(String topic, Object payload);

  void subscribe(String topic, BroadcastEventListener listener);

  void publishGlobal(String topic, Object payload);

  void subscribeGlobal(String topic, BroadcastEventListener listener);
}
