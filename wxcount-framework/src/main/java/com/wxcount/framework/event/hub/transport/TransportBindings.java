/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub.transport;

import java.util.Optional;

public final class TransportBindings {

  private final TransportPublisher publisher;

  private final TransportSubscriber subscriber;

  public TransportBindings(TransportPublisher publisher, TransportSubscriber subscriber) {
    this.publisher = publisher;
    this.subscriber = subscriber;
  }

  public static TransportBindings none() {
    return new TransportBindings(null, null);
  }

  public Optional<TransportPublisher> publisher() {
    return Optional.ofNullable(publisher);
  }

  public Optional<TransportSubscriber> subscriber() {
    return Optional.ofNullable(subscriber);
  }
}
