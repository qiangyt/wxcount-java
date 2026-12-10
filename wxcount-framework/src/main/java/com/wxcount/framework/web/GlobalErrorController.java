/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.ErrorResponse;
import com.wxcount.common.error.SystemErrorCode;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
public class GlobalErrorController implements ErrorController {

  private final GlobalExceptionHandler exceptionHandler;

  public GlobalErrorController(GlobalExceptionHandler exceptionHandler) {
    this.exceptionHandler = exceptionHandler;
  }

  @RequestMapping("/error")
  @SuppressWarnings({"PMD.AvoidCatchingGenericException"})
  public ResponseEntity<ErrorResponse> handleError(HttpServletRequest request) {
    try {
      Throwable ex = (Throwable) request.getAttribute(RequestDispatcher.ERROR_EXCEPTION);
      if (ex != null) {
        log.warn("error.dispatched status={} uri={}", readStatus(request), request.getRequestURI());
        return exceptionHandler.resolveException(unwrapServletException(ex), request);
      }

      int status = readStatus(request);
      log.warn("error.dispatched status={} uri={}", status, request.getRequestURI());
      String msgKey = statusMessage(status);
      ErrorResponse body =
          new ErrorResponse(SystemErrorCode.INTERNAL_ERROR.code(), msgKey, msgKey, null);
      return ResponseEntity.status(status).body(body);
    } catch (
        Exception
            e) {

      log.error("error.controller.internal error", e);
      ErrorResponse body =
          new ErrorResponse(
              SystemErrorCode.INTERNAL_ERROR.code(),
              SystemErrorCode.INTERNAL_ERROR.messageKey(),
              SystemErrorCode.INTERNAL_ERROR.messageKey(),
              null);
      return ResponseEntity.status(500).body(body);
    }
  }

  private static Throwable unwrapServletException(Throwable ex) {
    if (ex instanceof ServletException se && se.getCause() != null) {
      return se.getCause();
    }
    return ex;
  }

  private static int readStatus(HttpServletRequest request) {
    Object status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
    if (status instanceof Integer i) {
      return i;
    }
    return 500;
  }

  private static String statusMessage(int status) {
    return switch (status) {
      case 404 -> "wxcount.error.not_found";
      case 405 -> "wxcount.error.method_not_allowed";
      case 415 -> "wxcount.error.unsupported_media_type";
      default -> SystemErrorCode.INTERNAL_ERROR.messageKey();
    };
  }
}
