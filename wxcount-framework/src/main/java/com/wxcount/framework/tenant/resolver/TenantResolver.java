package com.wxcount.framework.tenant.resolver;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;

@FunctionalInterface
public interface TenantResolver {

  Optional<String> resolve(HttpServletRequest request);
}
