/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.resolver;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.framework.tenant.TenantErrorCode;
import com.wxcount.framework.tenant.TenantNotFoundException;
import com.wxcount.framework.tenant.routing.TenantDataSourceLookup;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
    prefix = "wxcount.tenant.routing",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
@Slf4j
public class TenantResolverChain {

  private final List<TenantResolver> resolvers;
  private final TenantDataSourceLookup lookup;

  public TenantResolverChain(List<TenantResolver> resolvers, TenantDataSourceLookup lookup) {
    this.resolvers = resolvers;
    this.lookup = lookup;
  }

  public Optional<String> resolve(HttpServletRequest request) {
    for (TenantResolver resolver : resolvers) {
      Optional<String> code;
      try {
        code = resolver.resolve(request);
      } catch (BadRequestException e) {
        log.warn(
            "Tenant resolver {} rejected: {}", resolver.getClass().getSimpleName(), e.getMessage());
        throw e;
      }
      if (code.isPresent()) {
        validateCodeExists(code.get(), resolver.getClass().getSimpleName());
        return code;
      }
    }
    return Optional.empty();
  }

  private void validateCodeExists(String code, String resolverName) {
    if (!lookup.getCodeToSchemaView().containsKey(code)) {
      throw new TenantNotFoundException(
          TenantErrorCode.TENANT_NOT_FOUND, new Object[] {code, resolverName});
    }
  }
}
