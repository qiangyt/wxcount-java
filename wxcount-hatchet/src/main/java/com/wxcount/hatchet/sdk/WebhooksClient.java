/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

public interface WebhooksClient {

  WebhookDto create(WebhookCreateOpts opts);
}
