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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("GlobalExceptionHandler - MethodNotSupported (405)")
class GlobalExceptionHandlerMethodNotSupportedTest {

  private MockMvc prodMockMvc;
  private MockMvc devMockMvc;

  private static ResourceBundleMessageSource i18nMessageSource() {
    ResourceBundleMessageSource ms = new ResourceBundleMessageSource();
    ms.setBasenames("i18n/messages", "i18n/wxcount-messages");
    ms.setDefaultLocale(Locale.ENGLISH);
    ms.setFallbackToSystemLocale(false);

    ms.setDefaultEncoding("UTF-8");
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
  @DisplayName(
      "PRODUCTION: POST to GET-only path -> 405 + code=SYS-3001 + messageKey=sys.internal_error + i18n method_not_allowed message")
  void production_methodNotSupported() throws Exception {
    prodMockMvc
        .perform(post("/stub/only-get").locale(Locale.ENGLISH))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(jsonPath("$.code").value("SYS-3001"))
        .andExpect(jsonPath("$.messageKey").value("sys.internal_error"))
        .andExpect(jsonPath("$.message").value("HTTP method not allowed"));
  }

  @Test
  @DisplayName(
      "DEVELOPMENT: POST to GET-only path -> 405 + same i18n message (consistent across levels)")
  void development_methodNotSupported() throws Exception {
    devMockMvc
        .perform(post("/stub/only-get").locale(Locale.ENGLISH))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(jsonPath("$.code").value("SYS-3001"))
        .andExpect(jsonPath("$.messageKey").value("sys.internal_error"))
        .andExpect(jsonPath("$.message").value("HTTP method not allowed"));
  }

  @RestController
  @RequestMapping(value = "/stub", produces = MediaType.APPLICATION_JSON_VALUE)
  static class StubController {

    @GetMapping("/only-get")
    String onlyGet() {
      return "ok";
    }
  }
}
