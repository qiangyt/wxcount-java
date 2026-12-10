/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.ErrorResponse;
import com.wxcount.common.json.JacksonHelper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("GlobalExceptionHandler - i18n 漏 key 兜底 + ConstraintViolation")
class GlobalExceptionHandlerMissingKeyTest {

  private HttpServletRequest request;

  private static ResourceBundleMessageSource emptyMessageSource() {
    ResourceBundleMessageSource ms = new ResourceBundleMessageSource();
    ms.setBasenames("i18n/non-existent-bundle");
    ms.setDefaultLocale(Locale.SIMPLIFIED_CHINESE);
    ms.setFallbackToSystemLocale(false);
    ms.setDefaultEncoding("UTF-8");
    return ms;
  }

  private static GlobalExceptionHandler handlerWith(FrameworkExceptionProperties props) {
    return new GlobalExceptionHandler(JacksonHelper.DEFAULT, props, null, emptyMessageSource());
  }

  @BeforeEach
  void setUp() {
    request = mock(HttpServletRequest.class);
    when(request.getMethod()).thenReturn("GET");
    when(request.getRequestURI()).thenReturn("/x");
  }

  private static FrameworkExceptionProperties prodProps() {
    FrameworkExceptionProperties p = new FrameworkExceptionProperties();
    p.getSanitize().setLevel(FrameworkExceptionProperties.SanitizeLevel.PRODUCTION);
    return p;
  }

  @Test
  @DisplayName(
      "handleNoResourceFound 漏 key → 404 + 英文 fallback \"Resource not found\"（不逃逸 NoSuchMessageException）")
  void noResourceFound_missingKey_englishFallback() {
    GlobalExceptionHandler handler = handlerWith(prodProps());
    NoResourceFoundException ex = new NoResourceFoundException(HttpMethod.GET, "/x", "/x");

    ResponseEntity<ErrorResponse> resp = handler.handleNoResourceFound(ex, request);

    assertThat(resp.getStatusCode().value()).isEqualTo(404);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo("SYS-3001");
    assertThat(resp.getBody().message()).isEqualTo("Resource not found");
  }

  @Test
  @DisplayName("handleMethodNotSupported 漏 key → 405 + 英文 fallback \"Method not allowed\"")
  void methodNotSupported_missingKey_englishFallback() {
    GlobalExceptionHandler handler = handlerWith(prodProps());
    HttpRequestMethodNotSupportedException ex =
        new HttpRequestMethodNotSupportedException("POST", Set.of("GET"));

    ResponseEntity<ErrorResponse> resp = handler.handleMethodNotSupported(ex, request);

    assertThat(resp.getStatusCode().value()).isEqualTo(405);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo("SYS-3001");
    assertThat(resp.getBody().message()).isEqualTo("Method not allowed");
  }

  @Test
  @DisplayName("handleThrowable（PRODUCTION）漏 sys.internal_error → 500 + message 降级为 key 字符串")
  void throwable_missingKey_fallsBackToKeyString() {
    GlobalExceptionHandler handler = handlerWith(prodProps());

    ResponseEntity<ErrorResponse> resp =
        handler.handleThrowable(new RuntimeException("boom"), request);

    assertThat(resp.getStatusCode().value()).isEqualTo(500);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo("SYS-3001");

    assertThat(resp.getBody().message()).isEqualTo("sys.internal_error");
  }

  @Test
  @DisplayName(
      "handleValidation 的 ConstraintViolationException 分支 → 400 + code=WXCOUNT-4000 + 字段错误进 args[0]")
  void validation_constraintViolation_branch() {
    GlobalExceptionHandler handler = handlerWith(prodProps());

    ConstraintViolation<?> violation = mock(ConstraintViolation.class);
    Path path = mock(Path.class);
    when(path.toString()).thenReturn("create.arg0.name");
    when(violation.getPropertyPath()).thenReturn(path);
    when(violation.getMessage()).thenReturn("must not be blank");
    ConstraintViolationException cve = new ConstraintViolationException(Set.of(violation));

    ResponseEntity<ErrorResponse> resp = handler.handleValidation(cve, request);

    assertThat(resp.getStatusCode().value()).isEqualTo(400);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo("WXCOUNT-4000");

    assertThat(resp.getBody().args()).isNotEmpty();
    String argsJson = String.valueOf(resp.getBody().args()[0]);
    assertThat(argsJson).contains("name");
    assertThat(argsJson).contains("must not be blank");
  }
}
