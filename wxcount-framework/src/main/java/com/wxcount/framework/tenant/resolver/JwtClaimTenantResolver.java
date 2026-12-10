/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.tenant.resolver;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.framework.tenant.TenantCodePattern;
import com.wxcount.framework.tenant.TenantErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
    prefix = "wxcount.tenant.routing",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
public class JwtClaimTenantResolver implements TenantResolver {

  @Override
  public Optional<String> resolve(HttpServletRequest request) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {

      return Optional.empty();
    }
    String code = jwt.getClaimAsString("tenant");
    if (code == null || code.isBlank()) {

      code = jwt.getClaimAsString("tenant_code");
    }
    if (code == null || code.isBlank()) {

      return Optional.empty();
    }
    if (!TenantCodePattern.matchesCode(code)) {
      throw new BadRequestException(
          TenantErrorCode.INVALID_CODE_FORMAT,
          "Invalid tenant code format (JWT claim tenant_code=" + code + ")");
    }
    return Optional.of(code);
  }
}
