/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.ErrorResponse;
import com.wxcount.common.json.JacksonHelper;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("GlobalExceptionHandler - NoResourceFound (404)")
class GlobalExceptionHandlerNoResourceFoundTest {

  private GlobalExceptionHandler prodHandler;
  private GlobalExceptionHandler devHandler;
  private HttpServletRequest request;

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
    prodHandler =
        new GlobalExceptionHandler(JacksonHelper.DEFAULT, prodProps, null, i18nMessageSource());

    FrameworkExceptionProperties devProps = new FrameworkExceptionProperties();
    devProps.getSanitize().setLevel(FrameworkExceptionProperties.SanitizeLevel.DEVELOPMENT);
    devHandler =
        new GlobalExceptionHandler(JacksonHelper.DEFAULT, devProps, null, i18nMessageSource());

    request = mock(HttpServletRequest.class);
    when(request.getMethod()).thenReturn("GET");
    when(request.getRequestURI()).thenReturn("/no-such-path");

    when(request.getLocale()).thenReturn(Locale.ENGLISH);
  }

  @Test
  @DisplayName(
      "PRODUCTION: NoResourceFoundException -> 404 + code=SYS-3001 + messageKey=sys.internal_error + i18n not_found message")
  void production_notFound() {
    NoResourceFoundException ex =
        new NoResourceFoundException(HttpMethod.GET, "/no-such-path", "/no-such-path");

    ResponseEntity<ErrorResponse> resp = prodHandler.handleNoResourceFound(ex, request);

    assertThat(resp.getStatusCode().value()).isEqualTo(404);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo("SYS-3001");
    assertThat(resp.getBody().messageKey()).isEqualTo("sys.internal_error");
    assertThat(resp.getBody().message()).isEqualTo("Resource not found");
  }

  @Test
  @DisplayName(
      "DEVELOPMENT: NoResourceFoundException -> 404 + same i18n message (404 does not expose ex.getMessage(), consistent across levels)")
  void development_notFound() {
    NoResourceFoundException ex =
        new NoResourceFoundException(HttpMethod.GET, "/no-such-path", "/no-such-path");

    ResponseEntity<ErrorResponse> resp = devHandler.handleNoResourceFound(ex, request);

    assertThat(resp.getStatusCode().value()).isEqualTo(404);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo("SYS-3001");
    assertThat(resp.getBody().messageKey()).isEqualTo("sys.internal_error");
    assertThat(resp.getBody().message()).isEqualTo("Resource not found");
  }

  @Test
  @DisplayName(
      "message contains no internal path details (404 means resource not found only, no stack/exception class leak)")
  void notFound_messageIsSanitized() {
    NoResourceFoundException ex =
        new NoResourceFoundException(HttpMethod.GET, "/no-such-path", "/no-such-path");

    ResponseEntity<ErrorResponse> resp = prodHandler.handleNoResourceFound(ex, request);

    assertThat(resp.getBody()).isNotNull();
    String message = resp.getBody().message();
    assertThat(message).doesNotContain("Exception");
    assertThat(message).doesNotContain("stack");
  }
}
