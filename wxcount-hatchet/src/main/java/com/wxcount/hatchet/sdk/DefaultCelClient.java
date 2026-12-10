/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.LinkedHashMap;
import java.util.Map;

public final class DefaultCelClient implements CelClient {

  private final HatchetRestTransport transport;

  public DefaultCelClient(HatchetRestTransport transport) {
    this.transport = transport;
  }

  @Override
  public CelDebugResultDto debug(String expression, String input, String metadata, String payload) {

    @SuppressWarnings("PMD.UseConcurrentHashMap")
    Map<String, Object> requestBody = new LinkedHashMap<>();
    requestBody.put("expression", expression);
    if (input != null) {
      requestBody.put("input", input);
    }
    if (metadata != null) {
      requestBody.put("metadata", metadata);
    }
    if (payload != null) {
      requestBody.put("payload", payload);
    }

    return transport.post("/api/v1/cel/debug", requestBody, CelDebugResultDto.class);
  }
}
