/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.convert;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

@AutoConfiguration
@ConditionalOnClass(RestClient.class)
@ConditionalOnProperty(prefix = "wxcount.document.convert", name = "base-url")
@EnableConfigurationProperties(ConvertProperties.class)
public class ConvertAutoConfiguration {

  @Bean
  @ConditionalOnMissingBean
  public FormatConverter formatConverter(ConvertProperties properties) {
    return new GotenbergFormatConverter(properties);
  }

  @Bean
  @ConditionalOnMissingBean
  public GotenbergHealthIndicator gotenbergHealthIndicator(ConvertProperties properties) {
    return new GotenbergHealthIndicator(properties);
  }
}
