/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.ErrorCode;
import com.wxcount.common.error.ErrorResponse;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.common.json.JacksonHelper;
import com.wxcount.framework.tenant.TenantContext;
import com.wxcount.framework.tenant.TenantContextNotSetException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("GlobalExceptionHandler - resolveMessage 分支")
class GlobalExceptionHandlerResolveMessageTest {

  private HttpServletRequest request;

  private static ResourceBundleMessageSource fullBundle() {
    ResourceBundleMessageSource ms = new ResourceBundleMessageSource();
    ms.setBasenames("i18n/messages", "i18n/wxcount-messages");
    ms.setDefaultLocale(Locale.SIMPLIFIED_CHINESE);
    ms.setFallbackToSystemLocale(false);
    ms.setDefaultEncoding("UTF-8");
    return ms;
  }

  private static ResourceBundleMessageSource emptyBundle() {
    ResourceBundleMessageSource ms = new ResourceBundleMessageSource();
    ms.setBasenames("i18n/non-existent-bundle");
    ms.setDefaultLocale(Locale.SIMPLIFIED_CHINESE);
    ms.setFallbackToSystemLocale(false);
    ms.setDefaultEncoding("UTF-8");
    return ms;
  }

  private static FrameworkExceptionProperties prodProps() {
    FrameworkExceptionProperties p = new FrameworkExceptionProperties();
    p.getSanitize().setLevel(FrameworkExceptionProperties.SanitizeLevel.PRODUCTION);
    return p;
  }

  @BeforeEach
  void setUp() {
    request = mock(HttpServletRequest.class);
    when(request.getMethod()).thenReturn("GET");
    when(request.getRequestURI()).thenReturn("/x");

    when(request.getLocale()).thenReturn(Locale.SIMPLIFIED_CHINESE);
  }

  private static ErrorCode codeOf(String code, String messageKey, boolean preserveRawMessage) {
    return new ErrorCode() {
      @Override
      public String code() {
        return code;
      }

      @Override
      public String messageKey() {
        return messageKey;
      }

      @Override
      public int httpStatus() {
        return 500;
      }

      @Override
      public String modulePrefix() {
        return "TEST";
      }

      @Override
      public int sequence() {
        return 1;
      }

      @Override
      public boolean preserveRawMessage() {
        return preserveRawMessage;
      }
    };
  }

  @Test
  @DisplayName("preserveRawMessage 错误码 → message=ex.getMessage()（不经 i18n 覆盖，保留原始错误）")
  void preserveRawMessageCode_passesThroughOriginalMessage() {
    GlobalExceptionHandler handler =
        new GlobalExceptionHandler(JacksonHelper.DEFAULT, prodProps(), null, fullBundle());

    InternalErrorException ex =
        new InternalErrorException(
            codeOf("TEST-0001", "test.preserve_raw_message", true), "unknown query [invalid]");

    ResponseEntity<ErrorResponse> resp = handler.handleBaseException(ex, request);

    assertThat(resp.getBody()).isNotNull();

    assertThat(resp.getBody().message()).isEqualTo("unknown query [invalid]");
  }

  @Test
  @DisplayName("未声明 preserveRawMessage 的错误码 → 正常走 i18n 翻译（messageKey 命中 bundle）")
  void nonPreserveRawMessageCode_translates() {
    GlobalExceptionHandler handler =
        new GlobalExceptionHandler(JacksonHelper.DEFAULT, prodProps(), null, fullBundle());

    InternalErrorException ex =
        new InternalErrorException(
            codeOf("TEST-0002", "sys.internal_error", false), "raw detail must be covered");

    ResponseEntity<ErrorResponse> resp = handler.handleBaseException(ex, request);

    assertThat(resp.getBody()).isNotNull();

    assertThat(resp.getBody().message()).isEqualTo("内部错误");
  }

  @Test
  @DisplayName("i18n 翻译成功：BaseException 带 sys.internal_error + 完整 bundle → message=中文翻译")
  void i18nSuccess_translates() {
    GlobalExceptionHandler handler =
        new GlobalExceptionHandler(JacksonHelper.DEFAULT, prodProps(), null, fullBundle());
    InternalErrorException ex = new InternalErrorException(SystemErrorCode.INTERNAL_ERROR);

    ResponseEntity<ErrorResponse> resp = handler.handleBaseException(ex, request);

    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().message()).isEqualTo("内部错误");
  }

  @Test
  @DisplayName(
      "i18n 漏 key：空 bundle → 捕获 NoSuchMessageException，fallback 到 ex.getMessage()（key 字符串）")
  void i18nMissingKey_fallsBackToExMessage() {
    GlobalExceptionHandler handler =
        new GlobalExceptionHandler(JacksonHelper.DEFAULT, prodProps(), null, emptyBundle());

    InternalErrorException ex = new InternalErrorException(SystemErrorCode.INTERNAL_ERROR);

    ResponseEntity<ErrorResponse> resp = handler.handleBaseException(ex, request);

    assertThat(resp.getBody()).isNotNull();

    assertThat(resp.getBody().message()).isEqualTo("sys.internal_error");
  }

  @Test
  @DisplayName(
      "safeGetCurrentTenantCode：tenantContext 抛 TenantContextNotSetException → 记 null，handler 正常返回")
  void tenantContextNotSet_loggedAsNull() {
    TenantContext tenantContext = mock(TenantContext.class);
    when(tenantContext.getCurrentTenantCode())
        .thenThrow(new TenantContextNotSetException("not set"));
    GlobalExceptionHandler handler =
        new GlobalExceptionHandler(JacksonHelper.DEFAULT, prodProps(), tenantContext, fullBundle());
    InternalErrorException ex = new InternalErrorException(SystemErrorCode.INTERNAL_ERROR);

    ResponseEntity<ErrorResponse> resp = handler.handleBaseException(ex, request);

    assertThat(resp.getStatusCode().value()).isEqualTo(500);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo("SYS-3001");
  }
}
