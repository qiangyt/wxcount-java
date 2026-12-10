/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.WebhookCreateOpts;
import com.wxcount.hatchet.sdk.WebhookDto;
import com.wxcount.hatchet.sdk.WebhookListResponse;
import com.wxcount.hatchet.sdk.WebhookUpdateOpts;
import com.wxcount.hatchet.sdk.WebhooksClient;
import java.util.List;
import tools.jackson.core.type.TypeReference;

public final class DefaultWebhooksClient implements WebhooksClient {

  private static final TypeReference<WebhookListResponse> LIST_TYPE_REF = new TypeReference<>() {};

  private final HatchetRestTransport transport;
  private final String tenantId;

  public DefaultWebhooksClient(HatchetRestTransport transport, String tenantId) {
    this.transport = transport;
    this.tenantId = tenantId;
  }

  @Override
  public List<WebhookDto> list() {
    requireTenantId();
    WebhookListResponse response = transport.get(webhooksPath(""), LIST_TYPE_REF);
    return response.rows() == null ? List.of() : response.rows();
  }

  @Override
  public WebhookDto create(WebhookCreateOpts opts) {
    requireTenantId();
    return transport.post(webhooksPath(""), opts, WebhookDto.class);
  }

  @Override
  public WebhookDto get(String name) {
    requireTenantId();
    return transport.get(webhookByNamePath(name), WebhookDto.class);
  }

  @Override
  public WebhookDto update(String name, WebhookUpdateOpts opts) {
    requireTenantId();
    return transport.patch(webhookByNamePath(name), opts, WebhookDto.class);
  }

  @Override
  public boolean delete(String name) {
    requireTenantId();
    transport.delete(webhookByNamePath(name), Void.class);
    return true;
  }

  private String webhooksPath(String suffix) {
    return "/api/v1/stable/tenants/"
        + HatchetRestTransport.encodeQueryParam(tenantId)
        + "/webhooks"
        + suffix;
  }

  private String webhookByNamePath(String name) {

    return webhooksPath("/" + HatchetRestTransport.encodeQueryParam(name));
  }

  private void requireTenantId() {
    HatchetRestTransport.requireTenantId(tenantId, "webhooks client");
  }
}
