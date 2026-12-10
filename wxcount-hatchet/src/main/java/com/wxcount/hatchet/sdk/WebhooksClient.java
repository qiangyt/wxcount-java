/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public interface WebhooksClient {

  List<WebhookDto> list();

  WebhookDto create(WebhookCreateOpts opts);

  WebhookDto get(String name);

  WebhookDto update(String name, WebhookUpdateOpts opts);

  boolean delete(String name);
}
