/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub.transport;

import com.wxcount.framework.event.hub.EventEnvelope;

public interface TransportPublisher {

  void publish(EventEnvelope evt);
}
