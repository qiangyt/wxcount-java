/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.jdbc;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public record JdbcUrl(
    String scheme,
    String user,
    String password,
    String host,
    Integer port,
    String database,
    Map<String, String> query) {

  public JdbcUrl {
    Objects.requireNonNull(scheme, "scheme must not be null");
    Objects.requireNonNull(host, "host must not be null");
    query = normalizeQuery(query);
  }

  @SuppressWarnings("PMD.ReturnEmptyCollectionRatherThanNull")
  private static Map<String, String> normalizeQuery(Map<String, String> query) {
    if (query == null) {
      return null;
    }
    return Collections.unmodifiableMap(new LinkedHashMap<>(query));
  }
}
