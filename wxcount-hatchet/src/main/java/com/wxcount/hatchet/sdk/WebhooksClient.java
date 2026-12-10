/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public interface WebhooksClient {

  WebhookDto create(WebhookCreateOpts opts);
}
