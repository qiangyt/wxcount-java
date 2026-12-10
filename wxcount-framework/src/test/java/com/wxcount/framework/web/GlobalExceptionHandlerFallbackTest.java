/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.json.JacksonHelper;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("GlobalExceptionHandler - Fallback")
class GlobalExceptionHandlerFallbackTest {

  private MockMvc prodMockMvc;
  private MockMvc devMockMvc;

  private static ResourceBundleMessageSource i18nMessageSource() {
    ResourceBundleMessageSource ms = new ResourceBundleMessageSource();
    ms.setBasenames("i18n/messages", "i18n/wxcount-messages");
    ms.setDefaultLocale(Locale.SIMPLIFIED_CHINESE);
    ms.setFallbackToSystemLocale(false);
    return ms;
  }

  @BeforeEach
  void setUp() {
    FrameworkExceptionProperties prodProps = new FrameworkExceptionProperties();
    prodProps.getSanitize().setLevel(FrameworkExceptionProperties.SanitizeLevel.PRODUCTION);
    prodMockMvc =
        MockMvcBuilders.standaloneSetup(new StubController())
            .setControllerAdvice(
                new GlobalExceptionHandler(
                    JacksonHelper.DEFAULT, prodProps, null, i18nMessageSource()))
            .build();

    FrameworkExceptionProperties devProps = new FrameworkExceptionProperties();
    devProps.getSanitize().setLevel(FrameworkExceptionProperties.SanitizeLevel.DEVELOPMENT);
    devMockMvc =
        MockMvcBuilders.standaloneSetup(new StubController())
            .setControllerAdvice(
                new GlobalExceptionHandler(
                    JacksonHelper.DEFAULT, devProps, null, i18nMessageSource()))
            .build();
  }

  @Test
  @DisplayName("PRODUCTION: unknown RuntimeException → 500 + code=SYS-3001 + NPE not leaked")
  void production_sanitizesMessage() throws Exception {
    var result =
        prodMockMvc
            .perform(get("/stub/oops"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code").value("SYS-3001"))
            .andReturn();

    String body = result.getResponse().getContentAsString();

    org.assertj.core.api.Assertions.assertThat(body).doesNotContain("NPE");
    org.assertj.core.api.Assertions.assertThat(body).doesNotContain("/var/");
  }

  @Test
  @DisplayName("DEVELOPMENT: unknown RuntimeException → 500 + body contains ex.getMessage()")
  void development_passesThroughMessage() throws Exception {
    var result =
        devMockMvc
            .perform(get("/stub/oops"))
            .andExpect(status().isInternalServerError())
            .andReturn();

    String body = result.getResponse().getContentAsString();
    org.assertj.core.api.Assertions.assertThat(body).contains("NPE at internal path /var/app");
  }

  @RestController
  @RequestMapping(value = "/stub", produces = MediaType.APPLICATION_JSON_VALUE)
  static class StubController {

    @GetMapping("/oops")
    void oops() {
      throw new RuntimeException("NPE at internal path /var/app/secrets");
    }
  }
}
