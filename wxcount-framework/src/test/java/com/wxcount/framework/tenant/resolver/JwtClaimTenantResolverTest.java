/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.tenant.resolver;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtClaimTenantResolverTest {

  private final JwtClaimTenantResolver resolver = new JwtClaimTenantResolver();
  private final MockHttpServletRequest request = new MockHttpServletRequest();

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  @DisplayName("reads tenant_code claim from the Jwt in SecurityContextHolder")
  void readsTenantCodeFromJwtClaim() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(jwtWithTenantCode("guolian"), null, List.of()));
    assertEquals("guolian", resolver.resolve(request).orElseThrow());
  }

  @Test
  @DisplayName("no Authentication (anonymous/pre-authenticated) → empty")
  void noAuthenticationReturnsEmpty() {
    assertTrue(resolver.resolve(request).isEmpty());
  }

  @Test
  @DisplayName("Jwt without tenant_code claim → empty")
  void jwtWithoutTenantCodeClaimReturnsEmpty() {
    Jwt jwt = Jwt.withTokenValue("x").header("alg", "HS256").claim("sub", "1").build();
    SecurityContextHolder.getContext()
        .setAuthentication(new UsernamePasswordAuthenticationToken(jwt, null, List.of()));
    assertTrue(resolver.resolve(request).isEmpty());
  }

  @Test
  @DisplayName("non-Jwt principal → empty")
  void nonJwtPrincipalReturnsEmpty() {
    SecurityContextHolder.getContext()
        .setAuthentication(new UsernamePasswordAuthenticationToken("not-a-jwt", null, List.of()));
    assertTrue(resolver.resolve(request).isEmpty());
  }

  private Jwt jwtWithTenantCode(String code) {
    return Jwt.withTokenValue("x")
        .header("alg", "HS256")
        .claim("tenant_code", code)
        .claim("sub", "1")
        .build();
  }
}
