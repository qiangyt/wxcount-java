/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

@Slf4j

@SuppressWarnings("PMD.GodClass")
public final class TraceContextPropagator {

  static final int TRACEPARENT_LENGTH = 55;

  static final String TRACEPARENT = "traceparent";

  private static final java.util.regex.Pattern TRACEPARENT_REGEX =
      java.util.regex.Pattern.compile("\"traceparent\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

  private static final int LOG_TRUNCATE_LIMIT = 100;

  private final Tracer tracer;
  private final Propagator propagator;

  public TraceContextPropagator(Tracer tracer, Propagator propagator) {
    if (tracer == null) {
      throw new HatchetArgumentException("Tracer must not be null");
    }
    if (propagator == null) {
      throw new HatchetArgumentException("Propagator must not be null");
    }
    this.tracer = tracer;
    this.propagator = propagator;
  }

  public Map<String, String> inject() {
    Span current = tracer.currentSpan();
    if (current == null || current.isNoop()) {
      if (log.isDebugEnabled()) {
        log.debug("[trace-context] inject no-op: no active span");
      }
      return new HashMap<>();
    }

    @SuppressWarnings("PMD.UseConcurrentHashMap")
    Map<String, String> carrier = new HashMap<>(1);
    propagator.inject(current.context(), carrier, MapPropagatorSetter.INSTANCE);
    if (log.isDebugEnabled()) {
      log.debug(
          "[trace-context] inject traceparent={} traceId={} spanId={}",
          carrier.get(TRACEPARENT),
          current.context().traceId(),
          current.context().spanId());
    }
    return carrier;
  }

  public Span.Builder extract(Map<String, String> carrier) {
    String raw = carrier == null ? null : carrier.get(TRACEPARENT);
    if (raw != null) {
      validateTraceparent(raw);
      if (log.isDebugEnabled()) {
        log.debug("[trace-context] extract traceparent={} length={}", raw, raw.length());
      }
    } else {
      if (log.isDebugEnabled()) {
        log.debug("[trace-context] extract no traceparent key in carrier, returning noop parent");
      }
    }
    return propagator.extract(
        carrier == null ? new HashMap<>() : carrier, MapPropagatorGetter.INSTANCE);
  }

  public TraceContext extractTraceContext(Map<String, String> carrier) {
    Span span = extract(carrier).start();
    return span.context();
  }

  public static String serializeAdditionalMetadata(Map<String, String> carrier) {
    StringBuilder sb = new StringBuilder(64);
    sb.append('{');
    boolean first = true;
    for (Map.Entry<String, String> entry : carrier.entrySet()) {
      if (!first) {
        sb.append(',');
      }
      sb.append('"').append(entry.getKey()).append("\":\"").append(entry.getValue()).append('"');
      first = false;
    }
    sb.append('}');
    return sb.toString();
  }

  public static Map<String, String> parseAdditionalMetadata(String metadata) {
    if (metadata == null || metadata.isBlank()) {
      return Map.of();
    }
    if (!metadata.trim().startsWith("{")) {
      log.warn(
          "[trace-context] additionalMetadata is not JSON envelope, skipping extract: {}",
          truncateForLog(metadata));
      return Map.of();
    }
    java.util.regex.Matcher m = TRACEPARENT_REGEX.matcher(metadata);
    if (!m.find()) {
      log.warn(
          "[trace-context] additionalMetadata has no traceparent key, skipping extract: {}",
          truncateForLog(metadata));
      return Map.of();
    }
    String value = m.group(1);
    if (value.isEmpty()) {
      log.warn("[trace-context] additionalMetadata traceparent value is empty, skipping extract");
      return Map.of();
    }
    return java.util.Collections.singletonMap(TRACEPARENT, value);
  }

  private static String truncateForLog(String s) {
    return s.length() > LOG_TRUNCATE_LIMIT ? s.substring(0, LOG_TRUNCATE_LIMIT) + "..." : s;
  }

  static void validateTraceparent(String value) {
    if (value == null || value.length() != TRACEPARENT_LENGTH) {
      throw new HatchetStateException(
          HatchetErrorCode.STATE_INVALID,
          "traceparent length must be "
              + TRACEPARENT_LENGTH
              + " (version-traceId-spanId-flags) but was "
              + (value == null ? "null" : value.length()));
    }

    if (value.charAt(2) != '-' || value.charAt(35) != '-' || value.charAt(52) != '-') {
      throw new HatchetStateException(
          HatchetErrorCode.STATE_INVALID, "traceparent dash positions invalid: " + value);
    }
    String version = value.substring(0, 2);
    if (!"00".equals(version)) {
      throw new HatchetStateException(
          HatchetErrorCode.STATE_INVALID,
          "traceparent version must be 00 (W3C v1) but was " + version);
    }
    String traceId = value.substring(3, 35);
    String spanId = value.substring(36, 52);
    String flags = value.substring(53, 55);
    if (!isHex(traceId) || !isHex(spanId) || !isHex(flags)) {
      throw new HatchetStateException(
          HatchetErrorCode.STATE_INVALID, "traceparent contains non-hex characters: " + value);
    }
    if (isAllZero(traceId) || isAllZero(spanId)) {
      throw new HatchetStateException(
          HatchetErrorCode.STATE_INVALID,
          "traceparent traceId/spanId must not be all-zero: " + value);
    }
  }

  private static boolean isHex(String s) {
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F'))) {
        return false;
      }
    }
    return true;
  }

  private static boolean isAllZero(String s) {
    for (int i = 0; i < s.length(); i++) {
      if (s.charAt(i) != '0') {
        return false;
      }
    }
    return true;
  }

  private enum MapPropagatorSetter implements Propagator.Setter<Map<String, String>> {
    INSTANCE;

    @Override
    public void set(Map<String, String> carrier, String key, String value) {
      carrier.put(key, value);
    }
  }

  public static TraceContextPropagator noOp() {
    return new TraceContextPropagator(Tracer.NOOP, NoOpPropagator.INSTANCE);
  }

  private static final class NoOpPropagator implements Propagator {
    static final NoOpPropagator INSTANCE = new NoOpPropagator();

    @Override
    public List<String> fields() {
      return List.of();
    }

    @SuppressWarnings("PMD.UncommentedEmptyMethodBody")
    @Override
    public <C> void inject(TraceContext tc, C carrier, Setter<C> setter) {

    }

    @Override
    public <C> Span.Builder extract(C carrier, Getter<C> getter) {
      return Span.Builder.NOOP;
    }
  }

  private enum MapPropagatorGetter implements Propagator.Getter<Map<String, String>> {
    INSTANCE;

    @Override
    public String get(Map<String, String> carrier, String key) {
      return carrier == null ? null : carrier.get(key);
    }
  }
}
