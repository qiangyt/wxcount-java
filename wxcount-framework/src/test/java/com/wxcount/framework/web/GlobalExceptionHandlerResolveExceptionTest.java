/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.ErrorResponse;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.common.json.JacksonHelper;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("GlobalExceptionHandler - resolveException dispatch")
class GlobalExceptionHandlerResolveExceptionTest {

  private GlobalExceptionHandler handler;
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
    FrameworkExceptionProperties props = new FrameworkExceptionProperties();
    props.getSanitize().setLevel(FrameworkExceptionProperties.SanitizeLevel.PRODUCTION);
    handler = new GlobalExceptionHandler(JacksonHelper.DEFAULT, props, null, i18nMessageSource());

    request = mock(HttpServletRequest.class);
    when(request.getMethod()).thenReturn("GET");
    when(request.getRequestURI()).thenReturn("/error");

    when(request.getLocale()).thenReturn(Locale.SIMPLIFIED_CHINESE);
  }

  @Test
  @DisplayName("BaseException → handleBaseException（按异常自带 500 + code=SYS-3001 + i18n 渲染 message）")
  void dispatch_baseException() {
    InternalErrorException ex = new InternalErrorException(SystemErrorCode.INTERNAL_ERROR);

    ResponseEntity<ErrorResponse> resp = handler.resolveException(ex, request);

    assertThat(resp.getStatusCode().value()).isEqualTo(500);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo("SYS-3001");
    assertThat(resp.getBody().messageKey()).isEqualTo("sys.internal_error");

    assertThat(resp.getBody().message()).isEqualTo("内部错误");
  }

  @Test
  @DisplayName(
      "HttpMessageNotReadableException → handleMessageNotReadable（400 + code=SYS-3007 INVALID_ARGUMENT）")
  void dispatch_messageNotReadable() {
    HttpMessageNotReadableException ex = mock(HttpMessageNotReadableException.class);

    ResponseEntity<ErrorResponse> resp = handler.resolveException(ex, request);

    assertThat(resp.getStatusCode().value()).isEqualTo(400);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo(SystemErrorCode.INVALID_ARGUMENT.code());
  }

  @Test
  @DisplayName("NoResourceFoundException → handleNoResourceFound（404 + i18n not_found 文案）")
  void dispatch_noResourceFound() {
    NoResourceFoundException ex = mock(NoResourceFoundException.class);

    ResponseEntity<ErrorResponse> resp = handler.resolveException(ex, request);

    assertThat(resp.getStatusCode().value()).isEqualTo(404);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo("SYS-3001");
    assertThat(resp.getBody().message()).isEqualTo("请求的资源未找到");
  }

  @Test
  @DisplayName("未知 Throwable → handleThrowable 兜底（500 + PRODUCTION 脱敏文案，不透出 ex.getMessage()）")
  void dispatch_fallbackThrowable() {
    RuntimeException ex = new RuntimeException("boom at /internal/secret");

    ResponseEntity<ErrorResponse> resp = handler.resolveException(ex, request);

    assertThat(resp.getStatusCode().value()).isEqualTo(500);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo("SYS-3001");

    assertThat(resp.getBody().message()).isEqualTo("内部错误");
    assertThat(resp.getBody().message()).doesNotContain("boom");
  }
}
