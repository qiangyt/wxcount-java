/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant;

import com.wxcount.framework.tenant.resolver.TenantResolverChain;
import com.wxcount.framework.tenant.resolver.TenantResolverFilter;
import jakarta.servlet.DispatcherType;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.servlet.FilterRegistrationBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("TenantAutoConfiguration - tenantResolverFilter bean method")
class TenantAutoConfigurationFilterBeanTest {

  @Test
  @DisplayName(
      "tenantResolverFilter: order=-99 + urlPatterns=/* + dispatcherTypes REQUEST only + filter type correct")
  void tenantResolverFilter_contract() {
    TenantAutoConfiguration config = new TenantAutoConfiguration();
    TenantResolverChain chain = mock(TenantResolverChain.class);
    TenantContext tenantContext = mock(TenantContext.class);
    TenantProperties properties = new TenantProperties();
    properties.getResolver().getFilter().setExcludedPrefixes(Set.of("/actuator"));

    FilterRegistrationBean<TenantResolverFilter> registration =
        config.tenantResolverFilter(chain, tenantContext, properties);

    assertThat(registration.getOrder()).isEqualTo(-99);
    assertThat(registration.getUrlPatterns()).containsExactly("/*");
    assertThat(registration.determineDispatcherTypes()).containsExactly(DispatcherType.REQUEST);
    assertThat(registration.getFilter()).isInstanceOf(TenantResolverFilter.class);
  }
}
