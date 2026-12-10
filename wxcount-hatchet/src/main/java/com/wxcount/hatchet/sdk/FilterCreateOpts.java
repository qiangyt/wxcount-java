/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.Map;

public record FilterCreateOpts(
    String workflowId, String expression, String scope, Map<String, Object> payload) {

  public FilterCreateOpts(String workflowId, String expression, String scope) {
    this(workflowId, expression, scope, Map.of());
  }
}
