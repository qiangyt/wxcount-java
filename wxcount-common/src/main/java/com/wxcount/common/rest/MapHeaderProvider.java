/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.rest;

import java.util.HashMap;
import java.util.Map;

public final class MapHeaderProvider implements HeaderProvider {

  private final Map<String, String> headers;

  public MapHeaderProvider(Map<String, String> initial) {
    this.headers = initial == null ? new HashMap<>() : new HashMap<>(initial);
  }

  @Override
  public Map<String, String> headers() {
    return headers;
  }

  @Override
  public MapHeaderProvider withBearerToken(String token) {
    if (token != null && !token.isBlank()) {
      headers.put("Authorization", "Bearer " + token);
    }
    return this;
  }

  @Override
  public MapHeaderProvider withHeader(String name, String value) {
    if (value != null) {
      headers.put(name, value);
    }
    return this;
  }
}
