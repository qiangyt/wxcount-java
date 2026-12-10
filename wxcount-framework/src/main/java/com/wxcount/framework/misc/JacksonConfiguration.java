/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.misc;

import com.wxcount.common.json.Jackson;
import com.wxcount.common.json.JacksonHelper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@Configuration
public class JacksonConfiguration {

  @Bean
  public ObjectMapper objectMapper(Jackson jackson) {
    return jackson.objectMapper();
  }

  @Bean
  public Jackson jackson() {
    return JacksonHelper.DEFAULT;
  }
}
