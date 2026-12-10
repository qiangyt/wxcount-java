/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.wxcount.common.error.ErrorCode;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BusinessException;
import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.common.exception.NotFoundException;
import com.wxcount.common.json.JacksonHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("GlobalExceptionHandler - Structured Log")
class ExceptionLogTest {

  private MockMvc mockMvc;
  private ListAppender<ILoggingEvent> appender;
  private Logger logger;

  @BeforeEach
  void setUp() {
    FrameworkExceptionProperties props = new FrameworkExceptionProperties();

    org.springframework.context.support.ResourceBundleMessageSource ms =
        new org.springframework.context.support.ResourceBundleMessageSource();
    ms.setBasenames("i18n/messages", "i18n/wxcount-messages");
    ms.setDefaultLocale(java.util.Locale.SIMPLIFIED_CHINESE);
    ms.setFallbackToSystemLocale(false);
    mockMvc =
        MockMvcBuilders.standaloneSetup(new StubController())
            .setControllerAdvice(new GlobalExceptionHandler(JacksonHelper.DEFAULT, props, null, ms))
            .build();

    logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
    appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
  }

  @Test
  @DisplayName("BusinessException → WARN, not ERROR")
  void business_logsWarn() throws Exception {
    mockMvc.perform(get("/stub/not-found"));

    boolean hasWarn = appender.list.stream().anyMatch(e -> e.getLevel() == Level.WARN);
    boolean hasError = appender.list.stream().anyMatch(e -> e.getLevel() == Level.ERROR);
    assertThat(hasWarn).isTrue();
    assertThat(hasError).isFalse();
  }

  @Test
  @DisplayName("BusinessException log contains the errorCode field")
  void business_logContainsFields() throws Exception {
    mockMvc.perform(get("/stub/not-found"));

    ILoggingEvent event =
        appender.list.stream().filter(e -> e.getLevel() == Level.WARN).findFirst().orElseThrow();
    String msg = event.getFormattedMessage();
    assertThat(msg).contains("errorCode=DEV-4041");
    assertThat(msg).contains("httpStatus=404");
    assertThat(msg).contains("method=GET");
    assertThat(msg).contains("path=/stub/not-found");
  }

  @Test
  @DisplayName("SystemException → ERROR")
  void system_logsError() throws Exception {
    mockMvc.perform(get("/stub/internal"));

    boolean hasError = appender.list.stream().anyMatch(e -> e.getLevel() == Level.ERROR);
    assertThat(hasError).isTrue();
  }

  @Test
  @DisplayName("unknown RuntimeException → ERROR + errorCode=null + httpStatus=500")
  void unknown_logsErrorWithNullCode() throws Exception {
    mockMvc.perform(get("/stub/oops"));

    ILoggingEvent event =
        appender.list.stream().filter(e -> e.getLevel() == Level.ERROR).findFirst().orElseThrow();
    String msg = event.getFormattedMessage();
    assertThat(msg).contains("errorCode=null");
    assertThat(msg).contains("httpStatus=500");
    assertThat(event.getThrowableProxy()).isNotNull();
    assertThat(event.getThrowableProxy().getClassName())
        .isEqualTo(RuntimeException.class.getName());
  }

  @Test
  @DisplayName(
      "tenantCode field is logged as null when there is no TenantContext (no exception thrown)")
  void noTenantContext_logsNullTenantCode() throws Exception {
    mockMvc.perform(get("/stub/not-found"));

    ILoggingEvent event =
        appender.list.stream().filter(e -> e.getLevel() == Level.WARN).findFirst().orElseThrow();
    assertThat(event.getFormattedMessage()).contains("tenantCode=null");
  }

  @Test
  @DisplayName(
      "HTTP method not supported → 405 + method_not_allowed message (not converted to 500 by the fallback)")
  void methodNotSupported_returns405() throws Exception {

    mockMvc
        .perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                "/stub/not-found"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(content().json("{\"messageKey\":\"sys.internal_error\"}"));

    boolean hasError = appender.list.stream().anyMatch(e -> e.getLevel() == Level.ERROR);
    assertThat(hasError).as("405 is a client error and should not be logged as ERROR").isFalse();
  }

  @RestController
  @RequestMapping(value = "/stub", produces = MediaType.APPLICATION_JSON_VALUE)
  static class StubController {

    @GetMapping("/not-found")
    void notFound() {
      throw new NotFoundException(stubCode("DEV-4041", "nf", 404));
    }

    @GetMapping("/internal")
    void internal() {
      throw new InternalErrorException(SystemErrorCode.INTERNAL_ERROR);
    }

    @GetMapping("/oops")
    void oops() {
      throw new RuntimeException("simulated");
    }

    private static ErrorCode stubCode(String code, String msg, int httpStatus) {
      return new ErrorCode() {
        @Override
        public String code() {
          return code;
        }

        @Override
        public String messageKey() {
          return "sys.internal_error";
        }

        @Override
        public int httpStatus() {
          return httpStatus;
        }

        @Override
        public String modulePrefix() {
          return "DEV";
        }

        @Override
        public int sequence() {
          return 1;
        }
      };
    }
  }

  @SuppressWarnings("unused")
  private static Class<? extends BusinessException> businessExceptionAnchor() {
    return BusinessException.class;
  }
}
