/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public final class DefaultWebhooksClient implements WebhooksClient {

  private final HatchetRestTransport transport;

  public DefaultWebhooksClient(HatchetRestTransport transport) {
    this.transport = transport;
  }

  @Override
  public WebhookDto create(WebhookCreateOpts opts) {
    return transport.post("/api/v1/webhooks", opts, WebhookDto.class);
  }
}
