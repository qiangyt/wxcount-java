/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.rest;

import com.wxcount.common.json.JacksonHelper;
import tools.jackson.core.type.TypeReference;

public final class JacksonHttpMessageSerializer implements HttpMessageSerializer {

  @Override
  public String serialize(Object body) {
    return JacksonHelper.str(body);
  }

  @Override
  public <T> T deserialize(String body, Class<T> type) {
    return JacksonHelper.from(body, type);
  }

  @Override
  public <T> T deserialize(String body, TypeReference<T> type) {
    return JacksonHelper.from(body, type);
  }
}
