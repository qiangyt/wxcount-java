/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.event.hub.transport;

import com.wxcount.framework.event.hub.EventEnvelope;
import java.util.function.Consumer;

public interface TransportSubscriber {

  void subscribe(String queue, Consumer<EventEnvelope> handler);
}
