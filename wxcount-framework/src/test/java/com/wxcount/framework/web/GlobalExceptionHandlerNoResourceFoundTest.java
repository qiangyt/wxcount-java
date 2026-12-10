/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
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
    ms.setDefaultLocale(Locale.SIMPLIFIED_CHINESE);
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

    when(request.getLocale()).thenReturn(Locale.SIMPLIFIED_CHINESE);
  }

  @Test
  @DisplayName(
      "PRODUCTION: NoResourceFoundException → 404 + code=SYS-3001 + messageKey=sys.internal_error + i18n not_found 文案")
  void production_notFound() {
    NoResourceFoundException ex =
        new NoResourceFoundException(HttpMethod.GET, "/no-such-path", "/no-such-path");

    ResponseEntity<ErrorResponse> resp = prodHandler.handleNoResourceFound(ex, request);

    assertThat(resp.getStatusCode().value()).isEqualTo(404);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo("SYS-3001");
    assertThat(resp.getBody().messageKey()).isEqualTo("sys.internal_error");
    assertThat(resp.getBody().message()).isEqualTo("请求的资源未找到");
  }

  @Test
  @DisplayName(
      "DEVELOPMENT: NoResourceFoundException → 404 + 同一 i18n 文案（404 不透出 ex.getMessage()，双级别行为一致）")
  void development_notFound() {
    NoResourceFoundException ex =
        new NoResourceFoundException(HttpMethod.GET, "/no-such-path", "/no-such-path");

    ResponseEntity<ErrorResponse> resp = devHandler.handleNoResourceFound(ex, request);

    assertThat(resp.getStatusCode().value()).isEqualTo(404);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo("SYS-3001");
    assertThat(resp.getBody().messageKey()).isEqualTo("sys.internal_error");
    assertThat(resp.getBody().message()).isEqualTo("请求的资源未找到");
  }

  @Test
  @DisplayName("message 不含内部路径细节（404 语义纯资源未找到，无堆栈/异常类名泄漏）")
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
