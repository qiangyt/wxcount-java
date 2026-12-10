/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public record WebhookDto(String id, String name, String url, List<String> workflowIds) {}
