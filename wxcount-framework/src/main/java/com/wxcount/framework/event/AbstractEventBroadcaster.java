/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event;

import com.wxcount.framework.tenant.TenantContext;

public abstract class AbstractEventBroadcaster implements EventBroadcaster {

  protected final BroadcastChannelRouter router;
  protected final BroadcastMessageSerializer serializer;
  protected final TenantContext tenantContext;
  protected final String sourceInstanceId;
  protected final boolean excludeSelf;

  protected AbstractEventBroadcaster(
      BroadcastChannelRouter router,
      BroadcastMessageSerializer serializer,
      TenantContext tenantContext,
      String sourceInstanceId,
      boolean excludeSelf) {
    this.router = router;
    this.serializer = serializer;
    this.tenantContext = tenantContext;
    this.sourceInstanceId = sourceInstanceId;
    this.excludeSelf = excludeSelf;
  }

  @Override
  public void publish(String topic, Object payload) {
    publishTo(router.tenantChannel(topic), topic, payload, tenantContext.getCurrentTenantCode());
  }

  @Override
  public void publishGlobal(String topic, Object payload) {
    publishTo(router.globalChannel(topic), topic, payload, null);
  }

  private void publishTo(String channel, String topic, Object payload, String tenantCode) {
    BroadcastEvent event =
        new BroadcastEvent(
            topic,
            serializer.serializePayload(payload),
            tenantCode,
            sourceInstanceId,
            System.currentTimeMillis());
    send(channel, serializer.serialize(event));
  }

  @Override
  public void subscribe(String topic, BroadcastEventListener listener) {
    subscribeAt(router.tenantChannel(topic), listener);
  }

  @Override
  public void subscribeGlobal(String topic, BroadcastEventListener listener) {
    subscribeAt(router.globalChannel(topic), listener);
  }

  private void subscribeAt(String channel, BroadcastEventListener listener) {
    subscribeChannel(
        channel,
        json -> {
          BroadcastEvent event = serializer.deserialize(json);
          if (excludeSelf && sourceInstanceId.equals(event.sourceInstanceId())) {
            return;
          }
          invokeWithTenant(event, listener);
        });
  }

  private void invokeWithTenant(BroadcastEvent event, BroadcastEventListener listener) {
    String tenantCode = event.tenantCode();
    if (tenantCode == null) {
      listener.onEvent(event);
      return;
    }
    tenantContext.setCurrentTenantCode(tenantCode);
    try {
      listener.onEvent(event);
    } finally {
      tenantContext.clear();
    }
  }

  protected abstract void send(String channel, String json);

  protected abstract void subscribeChannel(String channel, RawMessageHandler handler);

  @FunctionalInterface
  protected interface RawMessageHandler {
    void handle(String json);
  }
}
