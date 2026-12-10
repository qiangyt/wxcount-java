/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.sample;

import com.wxcount.framework.event.BroadcastEvent;
import com.wxcount.framework.event.BroadcastEventListener;
import com.wxcount.framework.event.EventBroadcaster;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("devtools")
@Component
@SuppressWarnings("PMD.LooseCoupling")
public class BroadcastEchoSample {

  private final EventBroadcaster eventBroadcaster;
  private final CopyOnWriteArrayList<BroadcastEvent> received = new CopyOnWriteArrayList<>();

  public BroadcastEchoSample(EventBroadcaster eventBroadcaster) {
    this.eventBroadcaster = eventBroadcaster;
  }

  public void subscribe(String topic, boolean global) {
    BroadcastEventListener listener = this::onEvent;
    if (global) {
      eventBroadcaster.subscribeGlobal(topic, listener);
    } else {
      eventBroadcaster.subscribe(topic, listener);
    }
  }

  public void trigger(String topic, String payload, boolean global) {
    if (global) {
      eventBroadcaster.publishGlobal(topic, payload);
    } else {
      eventBroadcaster.publish(topic, payload);
    }
  }

  private void onEvent(BroadcastEvent event) {
    received.add(event);
  }

  public List<BroadcastEvent> getReceived() {
    return List.copyOf(received);
  }

  public void clearReceived() {
    received.clear();
  }
}
