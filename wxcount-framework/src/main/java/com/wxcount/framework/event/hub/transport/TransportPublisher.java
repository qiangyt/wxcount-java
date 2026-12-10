/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.event.hub.transport;

import com.wxcount.framework.event.hub.EventEnvelope;

public interface TransportPublisher {

  void publish(EventEnvelope evt);
}
