/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.resolver;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.framework.tenant.TenantContext;
import com.wxcount.framework.tenant.TenantErrorCode;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.filter.OncePerRequestFilter;

@Slf4j
public class TenantResolverFilter extends OncePerRequestFilter {

  public static final Set<String> DEFAULT_EXCLUDED_PREFIXES =
      Set.of(
          "/devtools/",
          "/actuator/",
          "/swagger-ui/",
          "/v3/api-docs/",
          "/oauth2/",
          "/api/oauth2/",
          "/api/iam/register",

          "/api/platform/",

          "/idp/");

  private final TenantResolverChain chain;
  private final TenantContext tenantContext;
  private final Set<String> excludedPrefixes;

  public TenantResolverFilter(
      TenantResolverChain chain,
      TenantContext tenantContext,
      @Value("${wxcount.tenant.resolver.filter.excluded-prefixes:}") Set<String> excludedPrefixes) {
    this.chain = chain;
    this.tenantContext = tenantContext;

    Set<String> merged = new LinkedHashSet<>(DEFAULT_EXCLUDED_PREFIXES);
    merged.addAll(excludedPrefixes);
    this.excludedPrefixes = Set.copyOf(merged);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {

    if (request.getDispatcherType() == DispatcherType.ERROR) {
      filterChain.doFilter(request, response);
      return;
    }

    String path = request.getRequestURI();
    if (isExcluded(path)) {
      filterChain.doFilter(request, response);
      return;
    }

    Optional<String> code = chain.resolve(request);

    if (code.isEmpty()) {
      log.error("tenant.resolveFailed path={}", path);
      throw new BadRequestException(TenantErrorCode.REQUEST_MISSING, new Object[] {path});
    }

    try {
      tenantContext.setCurrentTenantCode(code.get());
      if (log.isDebugEnabled()) {
        log.debug("tenant.resolved path={} tenantCode={}", path, code.get());
      }
      filterChain.doFilter(request, response);
    } finally {
      tenantContext.clear();
    }
  }

  private boolean isExcluded(String path) {
    for (String prefix : excludedPrefixes) {
      if (path.startsWith(prefix)) {
        return true;
      }

      if (prefix.endsWith("/") && path.equals(prefix.substring(0, prefix.length() - 1))) {
        return true;
      }
    }
    return false;
  }

  @Override
  protected boolean shouldNotFilterErrorDispatch() {
    return true;
  }
}
