/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import io.micrometer.common.KeyValue;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class HatchetObservationHandler implements ObservationHandler<Observation.Context> {

  public static final String PARENT_CONTEXT_KEY = "hatchet.parent";

  public static final String SPAN_CONTEXT_KEY = "hatchet.span";

  private final boolean noOp;

  private final Tracer tracer;

  public HatchetObservationHandler(Tracer tracer) {
    this.tracer = tracer;

    this.noOp = tracer == null;
    if (this.noOp && log.isDebugEnabled()) {
      log.debug(
          "[hatchet-observation] handler constructed as no-op (tracer={})",
          tracer == null ? "null" : "present");
    }
  }

  public static HatchetObservationHandler noOp() {
    return new HatchetObservationHandler((Tracer) null);
  }

  public boolean isNoOp() {
    return noOp;
  }

  @Override
  public boolean supportsContext(Observation.Context context) {
    return !noOp;
  }

  @Override
  public void onStart(Observation.Context context) {
    if (noOp) {
      return;
    }
    Span span;
    try {
      Span.Builder builder = tracer.spanBuilder();
      TraceContext parent = context.get(PARENT_CONTEXT_KEY);
      if (parent != null) {
        builder.setParent(parent);
      } else {
        builder.setNoParent();
      }
      span = builder.start();
      context.put(SPAN_CONTEXT_KEY, span);
      if (log.isDebugEnabled()) {
        log.debug(
            "[hatchet-observation] onStart name={} parentTraceId={}",
            context.getName(),
            parent == null ? null : parent.traceId());
      }
    } catch (RuntimeException e) {

      log.warn(
          "[hatchet-observation] onStart failed (handler will skip span creation): {}",
          e.getMessage(),
          e);
      return;
    }

    int written = 0;
    for (KeyValue kv : context.getLowCardinalityKeyValues()) {
      String value = kv.getValue();
      if (value == null || value.isEmpty()) {
        continue;
      }
      String key = kv.getKey();
      try {
        span.tag(key, value);
        written++;
      } catch (RuntimeException e) {

        log.warn("[hatchet-observation] onStart tag failed key={}: {}", key, e.getMessage(), e);
      }
    }
    if (log.isDebugEnabled()) {
      log.debug("[hatchet-observation] onStart attached {} hatchet.* attributes", written);
    }
  }

  @Override
  public void onError(Observation.Context context) {
    if (noOp) {
      return;
    }
    try {
      Object raw = context.get(SPAN_CONTEXT_KEY);
      Throwable error = context.getError();
      if (raw instanceof Span span && error != null) {
        span.error(error);
      }
    } catch (RuntimeException e) {

      log.warn("[hatchet-observation] onError failed: {}", e.getMessage(), e);
    }
  }

  @Override
  public void onStop(Observation.Context context) {
    if (noOp) {
      return;
    }
    try {
      Object raw = context.remove(SPAN_CONTEXT_KEY);
      if (raw instanceof Span span) {
        span.end();
      }
    } catch (RuntimeException e) {

      log.warn("[hatchet-observation] onStop failed: {}", e.getMessage(), e);
    }
  }
}
