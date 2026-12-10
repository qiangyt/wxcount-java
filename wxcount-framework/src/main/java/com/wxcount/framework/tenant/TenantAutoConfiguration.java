/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant;

import com.wxcount.framework.tenant.resolver.TenantResolverChain;
import com.wxcount.framework.tenant.resolver.TenantResolverFilter;
import com.wxcount.framework.tenant.routing.SharedDataSourceConfig;
import com.wxcount.framework.tenant.routing.TenantDataSourceLookup;
import jakarta.servlet.DispatcherType;
import java.util.EnumSet;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

@AutoConfiguration
@ConditionalOnClass(TenantContext.class)
@ConditionalOnProperty(
    prefix = "wxcount.tenant.routing",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
@EnableConfigurationProperties(TenantProperties.class)
@Import({SharedDataSourceConfig.class, TenantContextConfiguration.class})
public class TenantAutoConfiguration {

  @Bean
  public FilterRegistrationBean<TenantResolverFilter> tenantResolverFilter(
      TenantResolverChain chain, TenantContext tenantContext, TenantProperties properties) {
    TenantResolverFilter filter =
        new TenantResolverFilter(
            chain, tenantContext, properties.getResolver().getFilter().getExcludedPrefixes());
    FilterRegistrationBean<TenantResolverFilter> registration = new FilterRegistrationBean<>();
    registration.setFilter(filter);

    registration.setOrder(-99);
    registration.addUrlPatterns("/*");
    registration.setDispatcherTypes(EnumSet.of(DispatcherType.REQUEST));
    return registration;
  }
}
