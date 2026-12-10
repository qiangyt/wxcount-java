/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.filter.OncePerRequestFilter;

@Slf4j
public class TraceParentResponseFilter extends OncePerRequestFilter {

  public static final String TRACEPARENT_HEADER = "traceparent";

  private static final String VERSION = "00";

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {

    SpanContext spanContext = Span.current().getSpanContext();
    if (spanContext.isValid()) {
      String traceparent =
          VERSION
              + '-'
              + spanContext.getTraceId()
              + '-'
              + spanContext.getSpanId()
              + '-'
              + spanContext.getTraceFlags().asHex();
      response.setHeader(TRACEPARENT_HEADER, traceparent);
      if (log.isDebugEnabled()) {
        log.debug(
            "trace.parentWritten path={} traceparent={}", request.getRequestURI(), traceparent);
      }
    }

    filterChain.doFilter(request, response);
  }
}
