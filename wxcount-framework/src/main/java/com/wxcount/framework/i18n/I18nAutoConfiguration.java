/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.i18n;

import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.support.ResourceBundleMessageSource;

@Slf4j
@Configuration
@EnableConfigurationProperties(I18nProperties.class)
public class I18nAutoConfiguration {

  private static final String BASENAME_MESSAGES = "i18n/messages";

  private static final String BASENAME_WXCOUNT_MESSAGES = "i18n/wxcount-messages";

  @Bean
  @Primary
  public MessageSource messageSource(I18nProperties properties) {
    ResourceBundleMessageSource source = new ResourceBundleMessageSource();
    List<String> basenames = new ArrayList<>(List.of(BASENAME_MESSAGES, BASENAME_WXCOUNT_MESSAGES));
    basenames.addAll(properties.getAdditionalBasenames());
    source.setBasenames(basenames.toArray(String[]::new));
    source.setDefaultEncoding("UTF-8");
    source.setFallbackToSystemLocale(false);
    source.setUseCodeAsDefaultMessage(false);
    return source;
  }
}
