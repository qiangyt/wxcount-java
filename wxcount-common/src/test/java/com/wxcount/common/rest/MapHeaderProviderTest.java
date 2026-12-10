/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.rest;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("MapHeaderProvider")
class MapHeaderProviderTest {

  @Test
  @DisplayName("headers(): returns the injected headers (including the initial headers)")
  void headers_returnsInjectedHeaders() {
    HeaderProvider provider = new MapHeaderProvider(Map.of("X-Tenant-Code", "t1"));
    assertEquals("t1", provider.headers().get("X-Tenant-Code"));
  }

  @Test
  @DisplayName("withBearerToken: adds Authorization: Bearer <token>")
  void withBearerToken_addsAuthorizationHeader() {
    HeaderProvider provider = new MapHeaderProvider(Map.of()).withBearerToken("abc123");
    assertEquals("Bearer abc123", provider.headers().get("Authorization"));
  }

  @Test
  @DisplayName("withBearerToken: null/blank token is ignored")
  void withBearerToken_nullOrBlankIgnored() {
    HeaderProvider nullToken = new MapHeaderProvider(Map.of()).withBearerToken(null);
    HeaderProvider blankToken = new MapHeaderProvider(Map.of()).withBearerToken("  ");
    assertNull(nullToken.headers().get("Authorization"));
    assertNull(blankToken.headers().get("Authorization"));
  }

  @Test
  @DisplayName("withHeader: adds a custom header (null value is ignored)")
  void withHeader_addsCustomHeader() {
    HeaderProvider provider =
        new MapHeaderProvider(Map.of())
            .withHeader("X-Request-Id", "tr1")
            .withHeader("X-Empty", null);
    assertEquals("tr1", provider.headers().get("X-Request-Id"));
    assertTrue(!provider.headers().containsKey("X-Empty"));
  }
}
