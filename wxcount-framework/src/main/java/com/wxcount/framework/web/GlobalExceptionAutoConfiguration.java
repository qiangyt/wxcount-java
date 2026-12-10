/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.ErrorResponse;
import com.wxcount.common.json.Jackson;
import com.wxcount.framework.tenant.TenantContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@EnableConfigurationProperties(FrameworkExceptionProperties.class)
public class GlobalExceptionAutoConfiguration {

  @Bean
  public GlobalExceptionHandler globalExceptionHandler(
      Jackson jackson,
      FrameworkExceptionProperties properties,
      ObjectProvider<TenantContext> tenantContextProvider,
      ObjectProvider<MessageSource> messageSourceProvider) {
    return new GlobalExceptionHandler(
        jackson,
        properties,
        tenantContextProvider.getIfAvailable(),
        messageSourceProvider.getIfAvailable());
  }

  @Bean
  public GlobalErrorController globalErrorController(GlobalExceptionHandler exceptionHandler) {
    return new GlobalErrorController(exceptionHandler);
  }
}
