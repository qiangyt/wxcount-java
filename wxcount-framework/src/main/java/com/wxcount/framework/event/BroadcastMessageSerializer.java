/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.event;

public interface BroadcastMessageSerializer {

  String serialize(BroadcastEvent event);

  BroadcastEvent deserialize(String json);

  String serializePayload(Object payload);

  <T> T deserializePayload(BroadcastEvent event, Class<T> type);
}
