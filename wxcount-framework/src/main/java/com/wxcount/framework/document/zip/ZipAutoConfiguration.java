/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.document.zip;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@EnableConfigurationProperties(ZipProperties.class)
public class ZipAutoConfiguration {

  @Bean
  @ConditionalOnMissingBean
  public SafeZipExtractor safeZipExtractor(ZipProperties properties) {
    return new SafeZipExtractor(properties);
  }
}
