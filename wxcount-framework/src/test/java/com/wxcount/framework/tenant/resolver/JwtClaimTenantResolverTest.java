/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.resolver;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.framework.tenant.TenantErrorCode;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtClaimTenantResolverTest {

  private final JwtClaimTenantResolver resolver = new JwtClaimTenantResolver();
  private final MockHttpServletRequest request = new MockHttpServletRequest();

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  @DisplayName("reads tenant claim (AS token, preferred) from the Jwt in SecurityContextHolder")
  void readsTenantFromJwtClaim() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                jwtWithClaims("tenant", "guolian"), null, List.of()));
    assertEquals("guolian", resolver.resolve(request).orElseThrow());
  }

  @Test
  @DisplayName(
      "only tenant_code claim (legacy claim name) → empty (no fallback, claim name finalized as tenant)")
  void tenantCodeOnlyClaimReturnsEmpty() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                jwtWithClaims("tenant_code", "minsheng"), null, List.of()));
    assertTrue(resolver.resolve(request).isEmpty());
  }

  @Test
  @DisplayName("tenant claim wins when both tenant and tenant_code present")
  void tenantWinsWhenBothPresent() {
    Jwt jwt =
        Jwt.withTokenValue("x")
            .header("alg", "EdDSA")
            .claim("tenant", "guolian")
            .claim("tenant_code", "minsheng")
            .claim("sub", "1")
            .build();
    SecurityContextHolder.getContext()
        .setAuthentication(new UsernamePasswordAuthenticationToken(jwt, null, List.of()));
    assertEquals("guolian", resolver.resolve(request).orElseThrow());
  }

  @Test
  @DisplayName("tenant claim is a blank string -> empty (treated as missing)")
  void blankTenantClaimReturnsEmpty() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                jwtWithClaims("tenant", "   "), null, List.of()));
    assertTrue(resolver.resolve(request).isEmpty());
  }

  @Test
  @DisplayName("tenant claim format invalid -> throws BadRequestException (INVALID_CODE_FORMAT)")
  void invalidTenantCodeFormatThrows() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                jwtWithClaims("tenant", "Guolian"), null, List.of()));
    BadRequestException ex =
        assertThrows(BadRequestException.class, () -> resolver.resolve(request));
    assertEquals(TenantErrorCode.INVALID_CODE_FORMAT, ex.getErrorCode());
  }

  @Test
  @DisplayName("no Authentication (anonymous/pre-authenticated) → empty")
  void noAuthenticationReturnsEmpty() {
    assertTrue(resolver.resolve(request).isEmpty());
  }

  @Test
  @DisplayName("Jwt without tenant claim → empty")
  void jwtWithoutTenantClaimReturnsEmpty() {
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

  private Jwt jwtWithClaims(String claimName, String code) {
    return Jwt.withTokenValue("x")
        .header("alg", "HS256")
        .claim(claimName, code)
        .claim("sub", "1")
        .build();
  }
}
