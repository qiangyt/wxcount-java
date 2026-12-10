package com.wxcount.framework.hatchet.sdk;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.propagation.Propagator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("TraceContextPropagator W3C traceparent inject/extract")
class TraceContextPropagatorTest {

  static final class W3CPropagator implements Propagator {
    static final String TRACEPARENT = "traceparent";

    @Override
    public List<String> fields() {
      return List.of(TRACEPARENT);
    }

    @Override
    public <C> void inject(TraceContext tc, C carrier, Setter<C> setter) {
      String flags = Boolean.TRUE.equals(tc.sampled()) ? "01" : "00";
      String value = "00-" + tc.traceId() + "-" + tc.spanId() + "-" + flags;
      setter.set(carrier, TRACEPARENT, value);
    }

    @Override
    public <C> Span.Builder extract(C carrier, Getter<C> getter) {
      String raw = getter.get(carrier, TRACEPARENT);
      if (raw == null) {
        return EmptyTraceSpanBuilder.INSTANCE;
      }
      String[] parts = raw.split("-");
      String traceId = parts[1];
      String spanId = parts[2];
      String flags = parts[3];
      Boolean sampled = "01".equals(flags);
      return new FromTraceContextSpanBuilder(new SimpleTraceContext(traceId, spanId, sampled));
    }
  }

  static final class SimpleTraceContext implements TraceContext {
    private final String traceId;
    private final String spanId;
    private final Boolean sampled;

    SimpleTraceContext(String traceId, String spanId, Boolean sampled) {
      this.traceId = traceId;
      this.spanId = spanId;
      this.sampled = sampled;
    }

    @Override
    public String traceId() {
      return traceId;
    }

    @Override
    public String parentId() {
      return null;
    }

    @Override
    public String spanId() {
      return spanId;
    }

    @Override
    public Boolean sampled() {
      return sampled;
    }
  }

  static final class SimpleSpan implements Span {
    private final TraceContext tc;

    SimpleSpan(TraceContext tc) {
      this.tc = tc;
    }

    @Override
    public boolean isNoop() {
      return false;
    }

    @Override
    public TraceContext context() {
      return tc;
    }

    @Override
    public Span start() {
      return this;
    }

    @Override
    public Span name(String s) {
      return this;
    }

    @Override
    public Span event(String s) {
      return this;
    }

    @Override
    public Span event(String s, long t, java.util.concurrent.TimeUnit u) {
      return this;
    }

    @Override
    public Span tag(String k, String v) {
      return this;
    }

    @Override
    public Span error(Throwable t) {
      return this;
    }

    @Override
    public void end() {}

    @Override
    public void end(long t, java.util.concurrent.TimeUnit u) {}

    @Override
    public void abandon() {}

    @Override
    public Span remoteServiceName(String s) {
      return this;
    }

    @Override
    public Span remoteIpAndPort(String s, int p) {
      return this;
    }
  }

  static final class FromTraceContextSpanBuilder implements Span.Builder {
    private final TraceContext tc;

    FromTraceContextSpanBuilder(TraceContext tc) {
      this.tc = tc;
    }

    @Override
    public Span.Builder setParent(TraceContext v) {
      return this;
    }

    @Override
    public Span.Builder setNoParent() {
      return this;
    }

    @Override
    public Span.Builder name(String s) {
      return this;
    }

    @Override
    public Span.Builder event(String s) {
      return this;
    }

    @Override
    public Span.Builder tag(String k, String v) {
      return this;
    }

    @Override
    public Span.Builder error(Throwable t) {
      return this;
    }

    @Override
    public Span.Builder kind(Span.Kind k) {
      return this;
    }

    @Override
    public Span.Builder remoteServiceName(String s) {
      return this;
    }

    @Override
    public Span.Builder remoteIpAndPort(String s, int p) {
      return this;
    }

    @Override
    public Span.Builder startTimestamp(long t, java.util.concurrent.TimeUnit u) {
      return this;
    }

    @Override
    public Span start() {
      return new SimpleSpan(tc);
    }
  }

  static final class EmptyTraceSpanBuilder implements Span.Builder {
    static final EmptyTraceSpanBuilder INSTANCE = new EmptyTraceSpanBuilder();

    @Override
    public Span.Builder setParent(TraceContext v) {
      return this;
    }

    @Override
    public Span.Builder setNoParent() {
      return this;
    }

    @Override
    public Span.Builder name(String s) {
      return this;
    }

    @Override
    public Span.Builder event(String s) {
      return this;
    }

    @Override
    public Span.Builder tag(String k, String v) {
      return this;
    }

    @Override
    public Span.Builder error(Throwable t) {
      return this;
    }

    @Override
    public Span.Builder kind(Span.Kind k) {
      return this;
    }

    @Override
    public Span.Builder remoteServiceName(String s) {
      return this;
    }

    @Override
    public Span.Builder remoteIpAndPort(String s, int p) {
      return this;
    }

    @Override
    public Span.Builder startTimestamp(long t, java.util.concurrent.TimeUnit u) {
      return this;
    }

    @Override
    public Span start() {
      return Span.NOOP;
    }
  }

  private static io.micrometer.tracing.Tracer mockTracerWithCurrent(TraceContext tc) {
    io.micrometer.tracing.Tracer t = Mockito.mock(io.micrometer.tracing.Tracer.class);
    Mockito.when(t.currentSpan()).thenReturn(new SimpleSpan(tc));
    return t;
  }

  private static io.micrometer.tracing.Tracer mockTracerNoSpan() {
    io.micrometer.tracing.Tracer t = Mockito.mock(io.micrometer.tracing.Tracer.class);
    Mockito.when(t.currentSpan()).thenReturn(Span.NOOP);
    return t;
  }

  private static TraceContextPropagator propagator(io.micrometer.tracing.Tracer t) {
    return new TraceContextPropagator(t, new W3CPropagator());
  }

  @Nested
  @DisplayName("inject")
  class Inject {

    @Test
    @DisplayName("当前有 active span → carrier 仅含单 key traceparent，55 字符 W3C 格式")
    void inject_withActiveSpan_shouldWriteW3CTraceparent() {
      String traceId = "0af7651916cd43dd8448eb211c80319c";
      String spanId = "b7ad6b7169203331";
      io.micrometer.tracing.Tracer t =
          mockTracerWithCurrent(new SimpleTraceContext(traceId, spanId, Boolean.TRUE));

      Map<String, String> carrier = propagator(t).inject();

      assertThat(carrier).hasSize(1);
      assertThat(carrier).containsKey("traceparent");
      String tp = carrier.get("traceparent");
      assertThat(tp).hasSize(55);
      assertThat(tp).isEqualTo("00-" + traceId + "-" + spanId + "-01");
    }

    @Test
    @DisplayName("当前 active span sampled=false → flags=00")
    void inject_withUnsampledSpan_shouldHaveFlagsZero() {
      io.micrometer.tracing.Tracer t =
          mockTracerWithCurrent(
              new SimpleTraceContext(
                  "0af7651916cd43dd8448eb211c80319c", "b7ad6b7169203331", Boolean.FALSE));

      Map<String, String> carrier = propagator(t).inject();

      assertThat(carrier.get("traceparent")).endsWith("-00");
    }

    @Test
    @DisplayName("当前无 active span（noop）→ 返回空 Map，不抛错")
    void inject_noActiveSpan_shouldReturnEmptyMap() {
      Map<String, String> carrier = propagator(mockTracerNoSpan()).inject();

      assertThat(carrier).isEmpty();
    }
  }

  @Nested
  @DisplayName("extract")
  class Extract {

    @Test
    @DisplayName("合法 traceparent → 返回的 span context 含相同 traceId/spanId")
    void extract_validTraceparent_shouldReturnParentContext() {
      String traceId = "0af7651916cd43dd8448eb211c80319c";
      String spanId = "b7ad6b7169203331";
      Map<String, String> carrier = new HashMap<>();
      carrier.put("traceparent", "00-" + traceId + "-" + spanId + "-01");

      Span span = propagator(mockTracerNoSpan()).extract(carrier).start();
      TraceContext parent = span.context();

      assertThat(parent).isNotNull();
      assertThat(parent.traceId()).isEqualTo(traceId);

      assertThat(parent.spanId()).isEqualTo(spanId);
      assertThat(parent.sampled()).isTrue();
    }

    @Test
    @DisplayName("合法 traceparent flags=00 → sampled=false")
    void extract_validTraceparentUnsampled_shouldReturnSampledFalse() {
      Map<String, String> carrier = new HashMap<>();
      carrier.put("traceparent", "00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-00");

      Span span = propagator(mockTracerNoSpan()).extract(carrier).start();
      TraceContext parent = span.context();

      assertThat(parent.sampled()).isFalse();
    }

    @Test
    @DisplayName("缺 traceparent key → 返回 noop span（不抛错）")
    void extract_missingTraceparentKey_shouldReturnNoopSpan() {
      Map<String, String> carrier = new HashMap<>();
      carrier.put("other-header", "irrelevant");

      Span span = propagator(mockTracerNoSpan()).extract(carrier).start();

      assertThat(span).isSameAs(Span.NOOP);
    }

    @Test
    @DisplayName("非法 traceparent（长度错）→ 抛 HatchetStateException(STATE_INVALID)")
    void extract_wrongLength_shouldThrowHatchetStateException() {
      Map<String, String> carrier = new HashMap<>();
      carrier.put(
          "traceparent", "00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331");

      assertThatThrownBy(() -> propagator(mockTracerNoSpan()).extract(carrier))
          .isInstanceOf(HatchetStateException.class)
          .extracting(t -> ((HatchetStateException) t).getErrorCode().messageKey())
          .isEqualTo(HatchetErrorCode.STATE_INVALID.messageKey());
    }

    @Test
    @DisplayName("非法 traceparent（含非 hex 字符）→ 抛 HatchetStateException")
    void extract_nonHexChar_shouldThrowHatchetStateException() {
      Map<String, String> carrier = new HashMap<>();

      carrier.put("traceparent", "00-0afz651916cd43dd8448eb211c80319c-b7ad6b7169203331-01");

      assertThatThrownBy(() -> propagator(mockTracerNoSpan()).extract(carrier))
          .isInstanceOf(HatchetStateException.class)
          .extracting(t -> ((HatchetStateException) t).getErrorCode().messageKey())
          .isEqualTo(HatchetErrorCode.STATE_INVALID.messageKey());
    }

    @Test
    @DisplayName("非法 traceparent（版本非 00）→ 抛 HatchetStateException")
    void extract_wrongVersion_shouldThrowHatchetStateException() {
      Map<String, String> carrier = new HashMap<>();
      carrier.put("traceparent", "ff-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01");

      assertThatThrownBy(() -> propagator(mockTracerNoSpan()).extract(carrier))
          .isInstanceOf(HatchetStateException.class)
          .extracting(t -> ((HatchetStateException) t).getErrorCode().messageKey())
          .isEqualTo(HatchetErrorCode.STATE_INVALID.messageKey());
    }

    @Test
    @DisplayName("非法 traceparent（空字符串）→ 抛 HatchetStateException")
    void extract_emptyString_shouldThrowHatchetStateException() {
      Map<String, String> carrier = new HashMap<>();
      carrier.put("traceparent", "");

      assertThatThrownBy(() -> propagator(mockTracerNoSpan()).extract(carrier))
          .isInstanceOf(HatchetStateException.class)
          .extracting(t -> ((HatchetStateException) t).getErrorCode().messageKey())
          .isEqualTo(HatchetErrorCode.STATE_INVALID.messageKey());
    }

    @Test
    @DisplayName("非法 traceparent（traceId 全 0）→ 抛 HatchetStateException")
    void extract_allZeroTraceId_shouldThrowHatchetStateException() {
      Map<String, String> carrier = new HashMap<>();
      carrier.put("traceparent", "00-00000000000000000000000000000000-b7ad6b7169203331-01");

      assertThatThrownBy(() -> propagator(mockTracerNoSpan()).extract(carrier))
          .isInstanceOf(HatchetStateException.class)
          .extracting(t -> ((HatchetStateException) t).getErrorCode().messageKey())
          .isEqualTo(HatchetErrorCode.STATE_INVALID.messageKey());
    }
  }

  @Nested
  @DisplayName("round-trip")
  class RoundTrip {

    @Test
    @DisplayName("先 inject → 用 carrier extract → 上下文 traceId/parentId 与原 span 一致")
    void injectThenExtract_shouldPreserveTraceAndParentSpan() {
      String traceId = "4bf92f3577b34da6a3ce929d0e0e4736";
      String spanId = "00f067aa0ba902b7";
      io.micrometer.tracing.Tracer t =
          mockTracerWithCurrent(new SimpleTraceContext(traceId, spanId, Boolean.TRUE));

      Map<String, String> carrier = propagator(t).inject();
      TraceContext parent = propagator(t).extract(carrier).start().context();

      assertThat(parent.traceId()).isEqualTo(traceId);
      assertThat(parent.spanId()).isEqualTo(spanId);
      assertThat(parent.sampled()).isTrue();
    }
  }

  @Nested
  @DisplayName("extractTraceContext")
  class ExtractTraceContext {

    @Test
    @DisplayName("合法 traceparent → 返 TraceContext（与 extract(Map).start().context() 等价）")
    void extractTraceContext_validTraceparent_shouldReturnTraceContext() {
      String traceId = "0af7651916cd43dd8448eb211c80319c";
      String spanId = "b7ad6b7169203331";
      Map<String, String> carrier = new HashMap<>();
      carrier.put("traceparent", "00-" + traceId + "-" + spanId + "-01");

      TraceContext parent = propagator(mockTracerNoSpan()).extractTraceContext(carrier);

      assertThat(parent).isNotNull();
      assertThat(parent.traceId()).isEqualTo(traceId);
      assertThat(parent.spanId()).isEqualTo(spanId);
      assertThat(parent.sampled()).isTrue();
    }

    @Test
    @DisplayName("缺 traceparent key → 返 not-null TraceContext 表示无 parent（不抛错）")
    void extractTraceContext_missingKey_shouldReturnSomeContext() {
      Map<String, String> carrier = new HashMap<>();

      TraceContext parent = propagator(mockTracerNoSpan()).extractTraceContext(carrier);

      assertThat(parent).isNotNull();

    }

    @Test
    @DisplayName("非法 traceparent → 抛 HatchetStateException（fail-fast，与旧 extract 一致）")
    void extractTraceContext_invalidTraceparent_shouldThrowHatchetStateException() {
      Map<String, String> carrier = new HashMap<>();
      carrier.put(
          "traceparent", "00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331");

      assertThatThrownBy(() -> propagator(mockTracerNoSpan()).extractTraceContext(carrier))
          .isInstanceOf(HatchetStateException.class)
          .extracting(t -> ((HatchetStateException) t).getErrorCode().messageKey())
          .isEqualTo(HatchetErrorCode.STATE_INVALID.messageKey());
    }

    @Test
    @DisplayName("round-trip inject → extractTraceContext 返的 TraceContext 与原 traceId 一致")
    void injectThenExtractTraceContext_shouldPreserveTraceId() {
      String traceId = "4bf92f3577b34da6a3ce929d0e0e4736";
      String spanId = "00f067aa0ba902b7";
      io.micrometer.tracing.Tracer t =
          mockTracerWithCurrent(new SimpleTraceContext(traceId, spanId, Boolean.TRUE));

      Map<String, String> carrier = propagator(t).inject();
      TraceContext parent = propagator(t).extractTraceContext(carrier);

      assertThat(parent.traceId()).isEqualTo(traceId);
      assertThat(parent.spanId()).isEqualTo(spanId);
    }
  }
}
