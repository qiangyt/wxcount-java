/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.ErrorCode;
import com.wxcount.common.error.ErrorResponse;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BadRequestException;
import com.wxcount.common.exception.BaseException;
import com.wxcount.common.exception.BusinessException;
import com.wxcount.common.json.Jackson;
import com.wxcount.framework.tenant.TenantContext;
import com.wxcount.framework.tenant.TenantContextNotSetException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.context.NoSuchMessageException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.servlet.support.RequestContextUtils;
import tools.jackson.core.JacksonException;

@SuppressWarnings({"PMD.GodClass", "PMD.TooManyMethods", "PMD.CouplingBetweenObjects"})
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

  private final FrameworkExceptionProperties properties;
  private final TenantContext tenantContext;
  private final MessageSource messageSource;
  private final Jackson jackson;

  @Autowired
  public GlobalExceptionHandler(
      Jackson jackson,
      FrameworkExceptionProperties properties,
      TenantContext tenantContext,
      MessageSource messageSource) {
    this.jackson = jackson;
    this.properties = properties;
    this.tenantContext = tenantContext;
    this.messageSource = messageSource;
  }

  public ResponseEntity<ErrorResponse> resolveException(Throwable ex, HttpServletRequest request) {
    if (ex instanceof BaseException be) {
      return handleBaseException(be, request);
    }
    if (ex instanceof MethodArgumentNotValidException
        || ex instanceof ConstraintViolationException
        || ex instanceof HandlerMethodValidationException) {
      return handleValidation((Exception) ex, request);
    }
    if (ex instanceof HttpMessageNotReadableException hmnr) {
      return handleMessageNotReadable(hmnr, request);
    }
    if (ex instanceof NoResourceFoundException nrf) {
      return handleNoResourceFound(nrf, request);
    }
    return handleThrowable(ex, request);
  }

  @ExceptionHandler(BaseException.class)
  public ResponseEntity<ErrorResponse> handleBaseException(
      BaseException ex, HttpServletRequest request) {
    int httpStatus = ex.getHttpStatus();

    if (ex instanceof BusinessException) {
      logStructured("WARN", ex, request, null);
    } else {
      logStructured("ERROR", ex, request, null);
    }

    String message = resolveMessage(ex, safeGetLocale(request));

    return ResponseEntity.status(httpStatus)
        .body(
            new ErrorResponse(ex.getCode(), message, ex.getErrorCode().messageKey(), ex.getArgs()));
  }

  private String resolveMessage(BaseException ex, Locale locale) {

    if (isDevtoolsErrorCode(ex.getErrorCode())) {
      return ex.getMessage();
    }

    if (ex.getErrorCode() != null) {
      String messageKey = ex.getErrorCode().messageKey();

      if (log.isDebugEnabled()) {
        log.debug(
            "resolveMessage: key={}, ms={}, locale={}",
            messageKey,
            messageSource != null ? messageSource.getClass().getSimpleName() : "null",
            locale);
      }
      if (messageKey != null && messageSource != null) {
        try {
          return messageSource.getMessage(messageKey, ex.getArgs(), locale);
        } catch (NoSuchMessageException e) {

          log.error("i18n key missing: {} (locale={})", messageKey, locale);
          return ex.getMessage();
        }
      }
    }

    return ex.getMessage();
  }

  private static boolean isDevtoolsErrorCode(ErrorCode errorCode) {

    return errorCode != null && "KB-2015".equals(errorCode.code());
  }

  @ExceptionHandler({
    MethodArgumentNotValidException.class,
    ConstraintViolationException.class,
    HandlerMethodValidationException.class
  })
  public ResponseEntity<ErrorResponse> handleValidation(Exception ex, HttpServletRequest request) {
    Map<String, Object> errors = collectValidationErrors(ex);
    log.warn(
        "Validation failed: method={} path={} errors={}",
        request.getMethod(),
        request.getRequestURI(),
        errors);

    String json = serializeValidationErrors(errors);
    BadRequestException be =
        new BadRequestException(ValidationErrorCode.VALIDATION_FAILED, new Object[] {json});

    return handleBaseException(be, request);
  }

  private String serializeValidationErrors(Map<String, Object> errors) {
    try {
      return jackson.objectMapper().writeValueAsString(errors);
    } catch (JacksonException e) {

      log.error("serialize validation errors failed", e);
      return "{}";
    }
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ErrorResponse> handleMessageNotReadable(
      HttpMessageNotReadableException ex, HttpServletRequest request) {
    log.warn(
        "Request body not readable: method={} path={} reason={}",
        request.getMethod(),
        request.getRequestURI(),
        ex.getMessage());

    BadRequestException be = new BadRequestException(SystemErrorCode.INVALID_ARGUMENT);

    return handleBaseException(be, request);
  }

  @ExceptionHandler({Exception.class, Throwable.class})
  public ResponseEntity<ErrorResponse> handleThrowable(Throwable ex, HttpServletRequest request) {
    logStructured("ERROR", ex, request, null);

    String message;
    if (isDevelopment()) {

      message = sanitizeDevMessage(ex);
    } else {

      String key = SystemErrorCode.INTERNAL_ERROR.messageKey();
      try {
        message = messageSource.getMessage(key, null, safeGetLocale(request));
      } catch (NoSuchMessageException e) {

        log.error("i18n key missing: {} (locale={})", key, safeGetLocale(request));
        message = key;
      }
    }
    ErrorResponse body =
        new ErrorResponse(
            SystemErrorCode.INTERNAL_ERROR.code(),
            message,
            SystemErrorCode.INTERNAL_ERROR.messageKey(),
            null);
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<ErrorResponse> handleNoResourceFound(
      NoResourceFoundException ex, HttpServletRequest request) {
    logStructured("WARN", ex, request, null);

    String msgKey = "wxcount.error.not_found";
    String message;
    try {
      message = messageSource.getMessage(msgKey, null, safeGetLocale(request));
    } catch (NoSuchMessageException e) {

      log.error("i18n key missing: {} (locale={})", msgKey, safeGetLocale(request));
      return ResponseEntity.status(HttpStatus.NOT_FOUND)
          .body(
              new ErrorResponse(
                  SystemErrorCode.INTERNAL_ERROR.code(),
                  "Resource not found",
                  SystemErrorCode.INTERNAL_ERROR.messageKey(),
                  null));
    }
    ErrorResponse body =
        new ErrorResponse(
            SystemErrorCode.INTERNAL_ERROR.code(),
            message,
            SystemErrorCode.INTERNAL_ERROR.messageKey(),
            null);
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<ErrorResponse> handleMethodNotSupported(
      HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
    logStructured("WARN", ex, request, null);
    String msgKey = "wxcount.error.method_not_allowed";
    String message;
    try {
      message = messageSource.getMessage(msgKey, null, safeGetLocale(request));
    } catch (NoSuchMessageException e) {

      log.error("i18n key missing: {} (locale={})", msgKey, safeGetLocale(request));
      return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
          .body(
              new ErrorResponse(
                  SystemErrorCode.INTERNAL_ERROR.code(),
                  "Method not allowed",
                  SystemErrorCode.INTERNAL_ERROR.messageKey(),
                  null));
    }
    ErrorResponse body =
        new ErrorResponse(
            SystemErrorCode.INTERNAL_ERROR.code(),
            message,
            SystemErrorCode.INTERNAL_ERROR.messageKey(),
            null);
    return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(body);
  }

  private boolean isDevelopment() {
    return properties.getSanitize().getLevel()
        == FrameworkExceptionProperties.SanitizeLevel.DEVELOPMENT;
  }

  private static String sanitizeDevMessage(Throwable ex) {
    String msg = ex.getMessage();
    return msg != null ? msg : SystemErrorCode.INTERNAL_ERROR.messageKey();
  }

  @SuppressWarnings({
    "PMD.UseConcurrentHashMap",
    "PMD.CyclomaticComplexity",
    "PMD.CognitiveComplexity"
  })
  private static Map<String, Object> collectValidationErrors(Exception ex) {
    Map<String, Object> details = new LinkedHashMap<>();
    if (ex instanceof MethodArgumentNotValidException manv) {
      for (FieldError fe : manv.getBindingResult().getFieldErrors()) {
        details.put(fe.getField(), fe.getDefaultMessage());
      }
    } else if (ex instanceof ConstraintViolationException cve) {
      for (ConstraintViolation<?> v : cve.getConstraintViolations()) {
        String path = v.getPropertyPath().toString();
        String field = path.contains(".") ? path.substring(path.lastIndexOf('.') + 1) : path;
        details.put(field, v.getMessage());
      }
    } else if (ex instanceof HandlerMethodValidationException hmv) {
      for (ParameterValidationResult r : hmv.getParameterValidationResults()) {
        String field = r.getMethodParameter().getParameterName();
        if (field == null) {
          field = "parameter" + r.getMethodParameter().getParameterIndex();
        }
        List<String> msgs = new ArrayList<>();
        for (org.springframework.context.MessageSourceResolvable e : r.getResolvableErrors()) {
          msgs.add(e.getDefaultMessage());
        }
        details.put(field, String.join("; ", msgs));
      }
    }
    return details;
  }

  @SuppressWarnings("PMD.UseConcurrentHashMap")
  private void logStructured(
      String level, Throwable ex, HttpServletRequest request, List<Object> ignored) {
    String tenantCode = safeGetCurrentTenantCode();
    String errorCode = extractErrorCode(ex);
    int httpStatus = extractHttpStatus(ex);
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("tenantCode", tenantCode);
    fields.put("errorCode", errorCode);
    fields.put("httpStatus", httpStatus);
    fields.put("method", request.getMethod());
    fields.put("path", request.getRequestURI());

    String msg = "Exception handled: " + fields;
    if ("WARN".equals(level)) {
      log.warn(msg, ex);
    } else {
      log.error(msg, ex);
    }
  }

  private String safeGetCurrentTenantCode() {
    if (tenantContext == null) {
      return null;
    }
    try {
      return tenantContext.getCurrentTenantCode();
    } catch (TenantContextNotSetException e) {
      return null;
    }
  }

  private static String extractErrorCode(Throwable ex) {
    if (ex instanceof BaseException be) {
      return be.getCode();
    }
    return null;
  }

  private static int extractHttpStatus(Throwable ex) {
    if (ex instanceof BaseException be) {
      return be.getHttpStatus();
    }
    return 500;
  }

  private static Locale safeGetLocale(HttpServletRequest request) {
    try {
      return RequestContextUtils.getLocale(request);
    } catch (IllegalStateException e) {
      return Locale.getDefault();
    }
  }
}
