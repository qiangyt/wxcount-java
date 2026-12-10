/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.ErrorResponse;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BusinessException;
import com.wxcount.common.exception.SystemException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.MultipartConfigElement;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Slf4j
public class RequestSizeLimitFilter extends OncePerRequestFilter {

  public static final long MAX_BODY_BYTES = 64L * 1024 * 1024;

  private final ObjectMapper objectMapper;
  private final long maxBodyBytes;
  private final int maxParameterCount;
  private final int maxPartCount;
  private final long maxFieldBytes;
  private final RequestCacheBudget cacheBudget;
  private final String uploadLocation;

  public RequestSizeLimitFilter(ObjectMapper objectMapper) {
    this(objectMapper, MAX_BODY_BYTES);
  }

  public RequestSizeLimitFilter(
      ObjectMapper objectMapper,
      long maxBodyBytes,
      int maxParameterCount,
      int maxPartCount,
      long maxFieldBytes) {
    this(
        objectMapper,
        maxBodyBytes,
        maxParameterCount,
        maxPartCount,
        TemporaryRequestCache.globalBudget(),
        maxFieldBytes,
        null);
  }

  public RequestSizeLimitFilter(
      ObjectMapper objectMapper,
      long maxBodyBytes,
      int maxParameterCount,
      int maxPartCount,
      long maxFieldBytes,
      MultipartConfigElement multipartConfig) {
    this(
        objectMapper,
        maxBodyBytes,
        maxParameterCount,
        maxPartCount,
        TemporaryRequestCache.globalBudget(),
        maxFieldBytes,
        multipartConfig == null ? null : multipartConfig.getLocation());
  }

  public RequestSizeLimitFilter(
      ObjectMapper objectMapper,
      long maxBodyBytes,
      int maxParameterCount,
      int maxPartCount,
      long maxFieldBytes,
      String uploadLocation) {
    this(
        objectMapper,
        maxBodyBytes,
        maxParameterCount,
        maxPartCount,
        TemporaryRequestCache.globalBudget(),
        maxFieldBytes,
        uploadLocation);
  }

  RequestSizeLimitFilter(ObjectMapper objectMapper, long maxBodyBytes) {
    this(
        objectMapper,
        maxBodyBytes,
        BoundedRequestWrapper.DEFAULT_MAX_PARAMETERS,
        BoundedRequestWrapper.DEFAULT_MAX_PARTS,
        TemporaryRequestCache.globalBudget());
  }

  RequestSizeLimitFilter(
      ObjectMapper objectMapper,
      long maxBodyBytes,
      int maxParameterCount,
      int maxPartCount,
      RequestCacheBudget cacheBudget) {
    this(
        objectMapper,
        maxBodyBytes,
        maxParameterCount,
        maxPartCount,
        cacheBudget,
        BoundedRequestWrapper.DEFAULT_MAX_FIELD_BYTES);
  }

  RequestSizeLimitFilter(
      ObjectMapper objectMapper,
      long maxBodyBytes,
      int maxParameterCount,
      int maxPartCount,
      RequestCacheBudget cacheBudget,
      long maxFieldBytes) {
    this(
        objectMapper,
        maxBodyBytes,
        maxParameterCount,
        maxPartCount,
        cacheBudget,
        maxFieldBytes,
        null);
  }

  private RequestSizeLimitFilter(
      ObjectMapper objectMapper,
      long maxBodyBytes,
      int maxParameterCount,
      int maxPartCount,
      RequestCacheBudget cacheBudget,
      long maxFieldBytes,
      String uploadLocation) {
    this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
    if (maxBodyBytes < 0
        || maxBodyBytes > Long.MAX_VALUE / 2L
        || maxParameterCount < 0
        || maxPartCount < 1
        || maxFieldBytes < 0
        || maxFieldBytes > Integer.MAX_VALUE) {
      throw new BusinessException(
          SystemErrorCode.INVALID_ARGUMENT, "Invalid request limit configuration");
    }
    this.maxBodyBytes = maxBodyBytes;
    this.maxParameterCount = maxParameterCount;
    this.maxPartCount = maxPartCount;
    this.maxFieldBytes = maxFieldBytes;
    this.cacheBudget = Objects.requireNonNull(cacheBudget, "cacheBudget must not be null");
    this.uploadLocation = uploadLocation;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    if (request.getContentLengthLong() > maxBodyBytes) {
      writeTooLargeResponse(request, response);
      return;
    }

    BoundedRequestWrapper boundedRequest = null;
    try {
      boundedRequest =
          new BoundedRequestWrapper(
              request,
              response,
              maxBodyBytes,
              maxParameterCount,
              maxPartCount,
              cacheBudget,
              uploadLocation,
              maxFieldBytes);
      filterChain.doFilter(boundedRequest, response);
    } catch (ServletException | IOException | RuntimeException ex) {
      if (boundedRequest != null) {
        boundedRequest.cleanup(ex);
      }
      if (isRequestBodyTooLarge(ex)) {
        writeTooLargeResponse(request, response);
      } else if (ex instanceof RequestParameterException businessException) {
        writeJsonResponse(
            response,
            businessException.getHttpStatus(),
            businessException.getCode(),
            businessException.getErrorCode().messageKey(),
            businessException.getMessage());
      } else if (ex
          instanceof RequestCacheBudget.RequestCacheBudgetExceededException budgetException) {
        writeJsonResponse(
            response,
            budgetException.getHttpStatus(),
            budgetException.getCode(),
            budgetException.getErrorCode().messageKey(),
            budgetException.getMessage());
      } else {
        throw ex;
      }
    } finally {
      if (boundedRequest != null && !request.isAsyncStarted()) {
        boundedRequest.cleanup();
      }
    }
  }

  long maxBodyBytes() {
    return maxBodyBytes;
  }

  private static boolean isRequestBodyTooLarge(Throwable error) {
    Throwable current = error;
    while (current != null) {
      if (current instanceof RequestBodyTooLargeException) {
        return true;
      }
      current = current.getCause();
    }
    return false;
  }

  private void writeTooLargeResponse(HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    if (response.isCommitted()) {
      log.warn(
          "Request body exceeded the {}-byte limit after response commit; closing connection, uri={}",
          maxBodyBytes,
          request.getRequestURI());
      closeResponse(response);
      return;
    }
    writeJsonResponse(
        response,
        HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE,
        SystemErrorCode.INVALID_ARGUMENT.code(),
        SystemErrorCode.INVALID_ARGUMENT.messageKey(),
        "Request body exceeds the " + maxBodyBytes + "-byte limit");
  }

  private void writeJsonResponse(
      HttpServletResponse response, int status, String code, String messageKey, String message)
      throws IOException {
    if (response.isCommitted()) {
      closeResponse(response);
      return;
    }
    response.resetBuffer();
    response.setStatus(status);
    response.setContentType("application/json;charset=UTF-8");
    response.setCharacterEncoding("UTF-8");
    ErrorResponse body = new ErrorResponse(code, message, messageKey, null);
    String json = serialize(body);
    byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
    response.setContentLengthLong(bytes.length);
    try {
      response.getOutputStream().write(bytes);
    } catch (IllegalStateException outputStreamUnavailable) {
      response.getWriter().write(json);
    }
  }

  private void closeResponse(HttpServletResponse response) {
    try {
      response.getOutputStream().close();
    } catch (IllegalStateException outputStreamUnavailable) {
      try {
        response.getWriter().close();
      } catch (IOException | RuntimeException closeFailure) {
        log.warn("Failed to close oversized request response", closeFailure);
      }
    } catch (IOException closeFailure) {
      log.warn("Failed to close oversized request response", closeFailure);
    }
  }

  private String serialize(ErrorResponse body) {
    try {
      return objectMapper.writeValueAsString(body);
    } catch (JacksonException ex) {
      throw new SystemException(SystemErrorCode.JSON_SERIALIZE_ERROR, ex);
    }
  }
}
