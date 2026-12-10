/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.rest;

import tools.jackson.core.type.TypeReference;

public interface HttpMessageSerializer {

  String serialize(Object body);

  <T> T deserialize(String body, Class<T> type);

  <T> T deserialize(String body, TypeReference<T> type);
}
