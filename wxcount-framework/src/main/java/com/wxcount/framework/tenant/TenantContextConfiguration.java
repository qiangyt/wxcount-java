/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TenantContextConfiguration {

  @Bean(name = "threadLocalTenantContext")
  public TenantContext threadLocalTenantContext() {
    return new ThreadLocalTenantContext();
  }
}
