/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.zip;

import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnClass(ZipArchiveInputStream.class)
@EnableConfigurationProperties(ZipProperties.class)
public class ZipAutoConfiguration {

  @Bean
  @ConditionalOnMissingBean
  public SafeZipExtractor safeZipExtractor(ZipProperties properties) {
    return new SafeZipExtractor(properties);
  }
}
