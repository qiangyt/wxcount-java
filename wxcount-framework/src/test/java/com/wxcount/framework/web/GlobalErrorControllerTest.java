/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.ErrorResponse;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.InternalErrorException;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("GlobalErrorController")
class GlobalErrorControllerTest {

  private GlobalExceptionHandler exceptionHandler;
  private GlobalErrorController controller;
  private HttpServletRequest request;

  @BeforeEach
  void setUp() {
    exceptionHandler = mock(GlobalExceptionHandler.class);
    controller = new GlobalErrorController(exceptionHandler);
    request = mock(HttpServletRequest.class);
    when(request.getRequestURI()).thenReturn("/error");
  }

  @Test
  @DisplayName(
      "ERROR_EXCEPTION present (not a ServletException) -> delegated as-is to resolveException")
  void withException_delegatesToResolveException() {
    InternalErrorException ex = new InternalErrorException(SystemErrorCode.INTERNAL_ERROR);
    when(request.getAttribute(RequestDispatcher.ERROR_EXCEPTION)).thenReturn(ex);
    ResponseEntity<ErrorResponse> expected =
        ResponseEntity.status(500)
            .body(
                new ErrorResponse("SYS-3001", "Internal server error", "sys.internal_error", null));
    when(exceptionHandler.resolveException(any(), eq(request))).thenReturn(expected);

    ResponseEntity<ErrorResponse> resp = controller.handleError(request);

    assertThat(resp.getStatusCode().value()).isEqualTo(500);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo("SYS-3001");

    verify(exceptionHandler).resolveException(eq(ex), eq(request));
  }

  @Test
  @DisplayName("ERROR_EXCEPTION is a ServletException -> unwrap root cause, then delegate")
  void withServletException_unwrapsCause() {
    InternalErrorException cause = new InternalErrorException(SystemErrorCode.INTERNAL_ERROR);
    ServletException servletException = new ServletException("wrapper", cause);
    when(request.getAttribute(RequestDispatcher.ERROR_EXCEPTION)).thenReturn(servletException);
    ResponseEntity<ErrorResponse> expected =
        ResponseEntity.status(500)
            .body(
                new ErrorResponse("SYS-3001", "Internal server error", "sys.internal_error", null));
    when(exceptionHandler.resolveException(any(), eq(request))).thenReturn(expected);

    ResponseEntity<ErrorResponse> resp = controller.handleError(request);

    assertThat(resp.getStatusCode().value()).isEqualTo(500);

    verify(exceptionHandler).resolveException(eq(cause), eq(request));
  }

  @Test
  @DisplayName("ERROR_EXCEPTION is a ServletException without cause -> no unwrap, delegate as-is")
  void withServletExceptionNoCause_keepsOriginal() {
    ServletException servletException = new ServletException("no cause");
    when(request.getAttribute(RequestDispatcher.ERROR_EXCEPTION)).thenReturn(servletException);
    ResponseEntity<ErrorResponse> expected =
        ResponseEntity.status(500)
            .body(
                new ErrorResponse("SYS-3001", "Internal server error", "sys.internal_error", null));
    when(exceptionHandler.resolveException(any(), eq(request))).thenReturn(expected);

    controller.handleError(request);

    verify(exceptionHandler).resolveException(eq(servletException), eq(request));
  }

  @Test
  @DisplayName(
      "no exception + status=404 -> 404 + code=SYS-3001 + message/messageKey=wxcount.error.not_found")
  void noException_status404() {
    when(request.getAttribute(RequestDispatcher.ERROR_EXCEPTION)).thenReturn(null);
    when(request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE)).thenReturn(404);

    ResponseEntity<ErrorResponse> resp = controller.handleError(request);

    assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo("SYS-3001");
    assertThat(resp.getBody().message()).isEqualTo("wxcount.error.not_found");
    assertThat(resp.getBody().messageKey()).isEqualTo("wxcount.error.not_found");
  }

  @Test
  @DisplayName(
      "no exception + status=405 -> 405 + message/messageKey=wxcount.error.method_not_allowed")
  void noException_status405() {
    when(request.getAttribute(RequestDispatcher.ERROR_EXCEPTION)).thenReturn(null);
    when(request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE)).thenReturn(405);

    ResponseEntity<ErrorResponse> resp = controller.handleError(request);

    assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().message()).isEqualTo("wxcount.error.method_not_allowed");
    assertThat(resp.getBody().messageKey()).isEqualTo("wxcount.error.method_not_allowed");
  }

  @Test
  @DisplayName(
      "no exception + status=415 -> 415 + message/messageKey=wxcount.error.unsupported_media_type")
  void noException_status415() {
    when(request.getAttribute(RequestDispatcher.ERROR_EXCEPTION)).thenReturn(null);
    when(request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE)).thenReturn(415);

    ResponseEntity<ErrorResponse> resp = controller.handleError(request);

    assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().message()).isEqualTo("wxcount.error.unsupported_media_type");
    assertThat(resp.getBody().messageKey()).isEqualTo("wxcount.error.unsupported_media_type");
  }

  @Test
  @DisplayName(
      "no exception + unknown status (e.g. 503) -> that status + message/messageKey=sys.internal_error")
  void noException_unknownStatus() {
    when(request.getAttribute(RequestDispatcher.ERROR_EXCEPTION)).thenReturn(null);
    when(request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE)).thenReturn(503);

    ResponseEntity<ErrorResponse> resp = controller.handleError(request);

    assertThat(resp.getStatusCode().value()).isEqualTo(503);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().message()).isEqualTo("sys.internal_error");
    assertThat(resp.getBody().messageKey()).isEqualTo("sys.internal_error");
  }

  @Test
  @DisplayName("no exception + status attribute missing -> defaults to 500 + sys.internal_error")
  void noException_missingStatus_defaults500() {
    when(request.getAttribute(RequestDispatcher.ERROR_EXCEPTION)).thenReturn(null);
    when(request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE)).thenReturn(null);

    ResponseEntity<ErrorResponse> resp = controller.handleError(request);

    assertThat(resp.getStatusCode().value()).isEqualTo(500);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().message()).isEqualTo("sys.internal_error");
  }

  @Test
  @DisplayName(
      "resolveException throws -> recursion guard falls back to 500 + code=SYS-3001 + message/messageKey=sys.internal_error")
  void resolveExceptionThrows_recursionGuard() {
    InternalErrorException ex = new InternalErrorException(SystemErrorCode.INTERNAL_ERROR);
    when(request.getAttribute(RequestDispatcher.ERROR_EXCEPTION)).thenReturn(ex);
    when(exceptionHandler.resolveException(any(), any()))
        .thenThrow(new RuntimeException("advice itself blew up"));

    ResponseEntity<ErrorResponse> resp = controller.handleError(request);

    assertThat(resp.getStatusCode().value()).isEqualTo(500);
    assertThat(resp.getBody()).isNotNull();
    assertThat(resp.getBody().code()).isEqualTo("SYS-3001");
    assertThat(resp.getBody().message()).isEqualTo("sys.internal_error");
    assertThat(resp.getBody().messageKey()).isEqualTo("sys.internal_error");
  }
}
