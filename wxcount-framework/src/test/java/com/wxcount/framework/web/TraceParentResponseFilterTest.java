/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.context.Scope;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class TraceParentResponseFilterTest {

  private static final String TRACE_ID = "0af7651916cd43dd8448eb211c80319c";
  private static final String SPAN_ID = "b7ad6b7169203331";

  private final TraceParentResponseFilter filter = new TraceParentResponseFilter();

  @Test
  @DisplayName("writes the W3C traceparent response header when there is an active sampled span")
  void shouldWriteCorrectTraceparentWhenActiveSampledSpan() throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();

    try (Scope ignored = currentSpan(TraceFlags.getSampled())) {
      filter.doFilter(new MockHttpServletRequest("GET", "/api/qa/ask"), response, chain());
    }

    assertThat(response.getHeader("traceparent"))
        .isEqualTo("00-" + TRACE_ID + "-" + SPAN_ID + "-01");
  }

  @Test
  @DisplayName("does not write the traceparent response header when there is no active span")
  void shouldNotWriteHeaderWhenNoActiveSpan() throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(new MockHttpServletRequest("GET", "/api/qa/ask"), response, chain());

    assertThat(response.getHeader("traceparent")).isNull();
  }

  @Test
  @DisplayName("traceparent ends with 00 when the active span is not sampled")
  void shouldWriteUnSampledFlagsWhenNotSampled() throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();

    try (Scope ignored = currentSpan(TraceFlags.getDefault())) {
      filter.doFilter(new MockHttpServletRequest("GET", "/api/qa/ask"), response, chain());
    }

    assertThat(response.getHeader("traceparent"))
        .isEqualTo("00-" + TRACE_ID + "-" + SPAN_ID + "-00");
  }

  private static Scope currentSpan(TraceFlags flags) {
    return Span.wrap(SpanContext.create(TRACE_ID, SPAN_ID, flags, TraceState.getDefault()))
        .makeCurrent();
  }

  private static MockFilterChain chain() {
    return new MockFilterChain();
  }
}
