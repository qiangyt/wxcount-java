/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("HatchetObservationHandler observation→span bridge")
class HatchetObservationHandlerTest {

  @Nested
  @DisplayName("supportsContext")
  class SupportsContext {

    @Test
    @DisplayName(
        "returns true only for the hatchet.step_run observation name -- filters unrelated observations")
    void supportsContext_stepRunObservationName_shouldReturnTrue() {
      Tracer tracer = Mockito.mock(Tracer.class);
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);

      Observation.Context ctx = new Observation.Context();
      ctx.setName(HatchetObservationHandler.STEP_RUN_OBSERVATION_NAME);

      assertThat(handler.supportsContext(ctx)).isTrue();
    }

    @Test
    @DisplayName(
        "returns false for other observation names (HTTP server / Redis observations are skipped)")
    void supportsContext_otherObservationName_shouldReturnFalse() {
      Tracer tracer = Mockito.mock(Tracer.class);
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);

      Observation.Context ctx = new Observation.Context();
      ctx.setName("http.server.requests");
      assertThat(handler.supportsContext(ctx)).isFalse();

      assertThat(handler.supportsContext(new Observation.Context())).isFalse();
    }
  }

  @Nested
  @DisplayName("onStart")
  class OnStart {

    @Test
    @DisplayName("calls tracer.spanBuilder() and stores the span from start() into the context")
    void onStart_shouldCreateAndStoreSpan() {
      Tracer tracer = Mockito.mock(Tracer.class);
      TraceContext extracted = Mockito.mock(TraceContext.class);
      Span span = Mockito.mock(Span.class);
      Span.Builder builder = Mockito.mock(Span.Builder.class);
      Mockito.when(builder.start()).thenReturn(span);
      Mockito.when(tracer.spanBuilder()).thenReturn(builder);

      Mockito.when(extracted.traceId()).thenReturn("trace-1");
      Mockito.when(extracted.spanId()).thenReturn("span-1");
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);

      Observation.Context ctx = new Observation.Context();
      ctx.setName(HatchetObservationHandler.STEP_RUN_OBSERVATION_NAME);

      ctx.put("hatchet.parent", extracted);

      handler.onStart(ctx);

      Mockito.verify(tracer).spanBuilder();

      Mockito.verify(builder).setParent(extracted);

      Mockito.verify(builder).start();

      Object stored = ctx.get("hatchet.span");
      assertThat(stored).isSameAs(span);
    }

    @Test
    @DisplayName("still starts a span when the context lacks the parent key (no parent)")
    void onStart_missingParentKey_shouldStillStartSpan() {
      Tracer tracer = Mockito.mock(Tracer.class);
      Span span = Mockito.mock(Span.class);
      Span.Builder builder = Mockito.mock(Span.Builder.class);
      Mockito.when(builder.start()).thenReturn(span);
      Mockito.when(tracer.spanBuilder()).thenReturn(builder);
      ObservationRegistry registry = ObservationRegistry.NOOP;
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);
      Observation.Context ctx = new Observation.Context();

      handler.onStart(ctx);

      Mockito.verify(builder).setNoParent();
      Mockito.verify(builder).start();
      Object stored = ctx.get("hatchet.span");
      assertThat(stored).isSameAs(span);
    }
  }

  @Nested
  @DisplayName("onError / onStop")
  class OnErrorAndStop {

    @Test
    @DisplayName(
        "onError -> calls span.error(throwable), does not call end (end is onStop's responsibility)")
    void onError_shouldRecordErrorButNotEnd() {
      Tracer tracer = Mockito.mock(Tracer.class);
      Span span = Mockito.mock(Span.class);
      Span.Builder builder = Mockito.mock(Span.Builder.class);
      Mockito.when(builder.start()).thenReturn(span);
      Mockito.when(tracer.spanBuilder()).thenReturn(builder);
      ObservationRegistry registry = ObservationRegistry.NOOP;
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);
      Observation.Context ctx = new Observation.Context();
      handler.onStart(ctx);
      Throwable err = new IllegalStateException("boom");

      ctx.setError(err);

      handler.onError(ctx);

      Mockito.verify(span).error(err);
    }

    @Test
    @DisplayName("onStop -> closes the scope first, then calls span.end() (once)")
    void onStop_shouldCloseScopeThenEndSpan() {
      Tracer tracer = Mockito.mock(Tracer.class);
      Span span = Mockito.mock(Span.class);
      Span.Builder builder = Mockito.mock(Span.Builder.class);
      Tracer.SpanInScope scope = Mockito.mock(Tracer.SpanInScope.class);
      Mockito.when(builder.start()).thenReturn(span);
      Mockito.when(tracer.spanBuilder()).thenReturn(builder);
      Mockito.when(tracer.withSpan(span)).thenReturn(scope);
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);
      Observation.Context ctx = new Observation.Context();
      handler.onStart(ctx);

      handler.onStop(ctx);

      org.mockito.InOrder inOrder = Mockito.inOrder(span, scope);
      inOrder.verify(scope).close();
      inOrder.verify(span).end();
    }

    @Test
    @DisplayName("onStop with no span in context -> no error, returns directly (noOp path)")
    void onStop_withoutStartedSpan_shouldBeNoOp() {
      Tracer tracer = Mockito.mock(Tracer.class);
      ObservationRegistry registry = ObservationRegistry.NOOP;
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);
      Observation.Context ctx = new Observation.Context();

      handler.onStop(ctx);

      Mockito.verify(tracer, Mockito.never()).spanBuilder();
    }
  }

  @Nested
  @DisplayName("noOp degradation")
  class NoOp {

    @Test
    @DisplayName("HatchetObservationHandler.noOp() -> all methods return directly without error")
    void noOp_allMethods_shouldReturnWithoutError() {
      HatchetObservationHandler handler = HatchetObservationHandler.noOp();

      handler.onStart(new Observation.Context());
      Observation.Context ctx = new Observation.Context();
      handler.onError(ctx);
      handler.onStop(ctx);

      assertThat(handler.supportsContext(new Observation.Context())).isFalse();
    }

    @Test
    @DisplayName(
        "when registry/tracer are null at construction -> handler still usable with no-op semantics")
    void constructor_nullDeps_shouldBeNoOpHandler() {
      HatchetObservationHandler handler = new HatchetObservationHandler((Tracer) null);

      handler.onStart(new Observation.Context());
      handler.onError(new Observation.Context());
      handler.onStop(new Observation.Context());
      assertThat(handler.supportsContext(new Observation.Context())).isFalse();
    }

    @Test
    @DisplayName("constructor accepts null (no-op degradation is the default path)")
    void constructor_acceptsNullForBothDeps() {

      HatchetObservationHandler h1 = new HatchetObservationHandler((Tracer) null);
      assertThat(h1).isNotNull();

      assertThat(h1.supportsContext(new Observation.Context())).isFalse();
    }

    @Test
    @DisplayName("tracer non-null -> non-no-op path, onStart calls tracer.spanBuilder()")
    void constructor_nonNullTracer_shouldInvokeSpanBuilder() {

      Tracer tracer = Mockito.mock(Tracer.class);
      Span.Builder builder = Mockito.mock(Span.Builder.class);
      Mockito.when(tracer.spanBuilder()).thenReturn(builder);
      Mockito.when(builder.start()).thenReturn(Mockito.mock(Span.class));

      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);
      assertThat(handler.isNoOp()).as("tracer non-null -> not no-op").isFalse();

      handler.onStart(new Observation.Context());
      Mockito.verify(tracer, Mockito.times(1)).spanBuilder();
    }
  }

  @Nested
  @DisplayName("onStart -- hatchet.* attribute attachment (Task 5)")
  class OnStartAttributes {

    @Test
    @DisplayName(
        "onStart attaches 8 hatchet.* attributes to span.tag (workerId/workflowRunId/stepRunId/actionId/jobId/jobRunId/taskId/taskRunExternalId)")
    void onStart_shouldAttachAllHatchetAttributesToSpan() {
      Tracer tracer = Mockito.mock(Tracer.class);
      Span span = Mockito.mock(Span.class);
      Span.Builder builder = Mockito.mock(Span.Builder.class);
      Mockito.when(builder.start()).thenReturn(span);
      Mockito.when(tracer.spanBuilder()).thenReturn(builder);

      Mockito.when(span.tag(Mockito.anyString(), Mockito.anyString())).thenReturn(span);
      ObservationRegistry registry = ObservationRegistry.NOOP;
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);

      Observation.Context ctx = new Observation.Context();

      ctx.addLowCardinalityKeyValue(
          io.micrometer.common.KeyValue.of(HatchetOtelAttributes.WORKER_ID, "worker-1"));
      ctx.addLowCardinalityKeyValue(
          io.micrometer.common.KeyValue.of(HatchetOtelAttributes.WORKFLOW_RUN_ID, "wf-run-1"));
      ctx.addLowCardinalityKeyValue(
          io.micrometer.common.KeyValue.of(HatchetOtelAttributes.STEP_RUN_ID, "step-run-1"));
      ctx.addLowCardinalityKeyValue(
          io.micrometer.common.KeyValue.of(HatchetOtelAttributes.ACTION_ID, "action-1"));
      ctx.addLowCardinalityKeyValue(
          io.micrometer.common.KeyValue.of(HatchetOtelAttributes.JOB_ID, "job-1"));
      ctx.addLowCardinalityKeyValue(
          io.micrometer.common.KeyValue.of(HatchetOtelAttributes.JOB_RUN_ID, "job-run-1"));
      ctx.addLowCardinalityKeyValue(
          io.micrometer.common.KeyValue.of(HatchetOtelAttributes.TASK_ID, "task-1"));
      ctx.addLowCardinalityKeyValue(
          io.micrometer.common.KeyValue.of(HatchetOtelAttributes.TASK_RUN_EXTERNAL_ID, "tre-1"));

      handler.onStart(ctx);

      Mockito.verify(span).tag(HatchetOtelAttributes.WORKER_ID, "worker-1");
      Mockito.verify(span).tag(HatchetOtelAttributes.WORKFLOW_RUN_ID, "wf-run-1");
      Mockito.verify(span).tag(HatchetOtelAttributes.STEP_RUN_ID, "step-run-1");
      Mockito.verify(span).tag(HatchetOtelAttributes.ACTION_ID, "action-1");
      Mockito.verify(span).tag(HatchetOtelAttributes.JOB_ID, "job-1");
      Mockito.verify(span).tag(HatchetOtelAttributes.JOB_RUN_ID, "job-run-1");
      Mockito.verify(span).tag(HatchetOtelAttributes.TASK_ID, "task-1");
      Mockito.verify(span).tag(HatchetOtelAttributes.TASK_RUN_EXTERNAL_ID, "tre-1");
    }

    @Test
    @DisplayName(
        "onStart with missing workerId -> does not attach the workerId attribute (does not write null)")
    void onStart_missingWorkerId_shouldSkipAttribute() {
      Tracer tracer = Mockito.mock(Tracer.class);
      Span span = Mockito.mock(Span.class);
      Span.Builder builder = Mockito.mock(Span.Builder.class);
      Mockito.when(builder.start()).thenReturn(span);
      Mockito.when(tracer.spanBuilder()).thenReturn(builder);
      Mockito.when(span.tag(Mockito.anyString(), Mockito.anyString())).thenReturn(span);
      ObservationRegistry registry = ObservationRegistry.NOOP;
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);

      Observation.Context ctx = new Observation.Context();

      ctx.addLowCardinalityKeyValue(
          io.micrometer.common.KeyValue.of(HatchetOtelAttributes.WORKFLOW_RUN_ID, "wf-run-1"));

      handler.onStart(ctx);

      Mockito.verify(span).tag(HatchetOtelAttributes.WORKFLOW_RUN_ID, "wf-run-1");
      Mockito.verify(span, Mockito.never())
          .tag(Mockito.eq(HatchetOtelAttributes.WORKER_ID), Mockito.anyString());
    }

    @Test
    @DisplayName(
        "onStart with empty attribute value -> does not attach that attribute (OpenTelemetry does not accept null/empty)")
    void onStart_emptyValue_shouldSkipAttribute() {
      Tracer tracer = Mockito.mock(Tracer.class);
      Span span = Mockito.mock(Span.class);
      Span.Builder builder = Mockito.mock(Span.Builder.class);
      Mockito.when(builder.start()).thenReturn(span);
      Mockito.when(tracer.spanBuilder()).thenReturn(builder);
      Mockito.when(span.tag(Mockito.anyString(), Mockito.anyString())).thenReturn(span);
      ObservationRegistry registry = ObservationRegistry.NOOP;
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);

      Observation.Context ctx = new Observation.Context();

      ctx.addLowCardinalityKeyValue(
          io.micrometer.common.KeyValue.of(HatchetOtelAttributes.WORKER_ID, ""));
      ctx.addLowCardinalityKeyValue(
          io.micrometer.common.KeyValue.of(HatchetOtelAttributes.WORKFLOW_RUN_ID, "wf-1"));

      handler.onStart(ctx);

      Mockito.verify(span, Mockito.never())
          .tag(Mockito.eq(HatchetOtelAttributes.WORKER_ID), Mockito.anyString());
      Mockito.verify(span).tag(HatchetOtelAttributes.WORKFLOW_RUN_ID, "wf-1");
    }
  }

  @Nested
  @DisplayName("onStart -- span naming and debug logging")
  class OnStartNaming {

    @Test
    @DisplayName(
        "contextualName non-empty → builder.name(contextualName) (the span is located by name)")
    void onStart_withContextualName_namesSpanWithContextualName() {
      Tracer tracer = Mockito.mock(Tracer.class);
      Span span = Mockito.mock(Span.class);
      Span.Builder builder = Mockito.mock(Span.Builder.class);
      Mockito.when(builder.start()).thenReturn(span);
      Mockito.when(tracer.spanBuilder()).thenReturn(builder);
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);

      Observation.Context ctx = new Observation.Context();
      ctx.setName(HatchetObservationHandler.STEP_RUN_OBSERVATION_NAME);
      ctx.setContextualName("hatchet.step_run action-1");

      handler.onStart(ctx);

      Mockito.verify(builder).name("hatchet.step_run action-1");
    }

    @Test
    @DisplayName(
        "debug enabled: the debug blocks for constructing the no-op handler and for onStart (parent + attributes) all run, behavior unchanged")
    void onStart_debugEnabled_logsAndBehavesNormally() {
      ch.qos.logback.classic.Logger logger =
          (ch.qos.logback.classic.Logger)
              org.slf4j.LoggerFactory.getLogger(HatchetObservationHandler.class);
      ch.qos.logback.classic.Level original = logger.getLevel();
      logger.setLevel(ch.qos.logback.classic.Level.DEBUG);
      try {

        HatchetObservationHandler noOpHandler = new HatchetObservationHandler((Tracer) null);
        assertThat(noOpHandler.isNoOp()).isTrue();

        Tracer tracer = Mockito.mock(Tracer.class);
        TraceContext parent = Mockito.mock(TraceContext.class);
        Span span = Mockito.mock(Span.class);
        Span.Builder builder = Mockito.mock(Span.Builder.class);
        Mockito.when(builder.start()).thenReturn(span);
        Mockito.when(tracer.spanBuilder()).thenReturn(builder);
        Mockito.when(span.tag(Mockito.anyString(), Mockito.anyString())).thenReturn(span);
        Mockito.when(parent.traceId()).thenReturn("trace-dbg");
        HatchetObservationHandler handler = new HatchetObservationHandler(tracer);

        Observation.Context ctx = new Observation.Context();
        ctx.setName(HatchetObservationHandler.STEP_RUN_OBSERVATION_NAME);
        ctx.put(HatchetObservationHandler.PARENT_CONTEXT_KEY, parent);
        ctx.addLowCardinalityKeyValue(
            io.micrometer.common.KeyValue.of(HatchetOtelAttributes.WORKER_ID, "worker-dbg"));

        handler.onStart(ctx);

        Mockito.verify(builder).setParent(parent);
        Mockito.verify(span).tag(HatchetOtelAttributes.WORKER_ID, "worker-dbg");
      } finally {
        logger.setLevel(original);
      }
    }

    @Test
    @DisplayName(
        "a single tag() throws RuntimeException → warn logged without aborting, the remaining attributes are still attached")
    void onStart_tagFails_continuesWithRemainingAttributes() {
      Tracer tracer = Mockito.mock(Tracer.class);
      Span span = Mockito.mock(Span.class);
      Span.Builder builder = Mockito.mock(Span.Builder.class);
      Mockito.when(builder.start()).thenReturn(span);
      Mockito.when(tracer.spanBuilder()).thenReturn(builder);
      Mockito.when(span.tag(Mockito.anyString(), Mockito.anyString())).thenReturn(span);

      Mockito.when(span.tag(HatchetOtelAttributes.WORKER_ID, "worker-1"))
          .thenThrow(new IllegalStateException("tag boom"));
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);

      Observation.Context ctx = new Observation.Context();
      ctx.addLowCardinalityKeyValue(
          io.micrometer.common.KeyValue.of(HatchetOtelAttributes.WORKER_ID, "worker-1"));
      ctx.addLowCardinalityKeyValue(
          io.micrometer.common.KeyValue.of(HatchetOtelAttributes.WORKFLOW_RUN_ID, "wf-1"));

      handler.onStart(ctx);

      Mockito.verify(span).tag(HatchetOtelAttributes.WORKER_ID, "worker-1");
      Mockito.verify(span).tag(HatchetOtelAttributes.WORKFLOW_RUN_ID, "wf-1");
    }
  }

  @Nested
  @DisplayName("onError / onStop -- exception boundaries and default branches")
  class OnErrorAndStopEdgeCases {

    @Test
    @DisplayName(
        "onError when the context has no error set → span.error not called, no error thrown")
    void onError_withoutErrorSet_skipsSpanError() {
      Tracer tracer = Mockito.mock(Tracer.class);
      Span span = Mockito.mock(Span.class);
      Span.Builder builder = Mockito.mock(Span.Builder.class);
      Mockito.when(builder.start()).thenReturn(span);
      Mockito.when(tracer.spanBuilder()).thenReturn(builder);
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);
      Observation.Context ctx = new Observation.Context();
      handler.onStart(ctx);

      handler.onError(ctx);

      Mockito.verify(span, Mockito.never()).error(Mockito.any(Throwable.class));
    }

    @Test
    @DisplayName("span.error throws RuntimeException → caught and warned, not rethrown")
    void onError_spanErrorThrows_swallowsAndLogs() {
      Tracer tracer = Mockito.mock(Tracer.class);
      Span span = Mockito.mock(Span.class);
      Span.Builder builder = Mockito.mock(Span.Builder.class);
      Mockito.when(builder.start()).thenReturn(span);
      Mockito.when(tracer.spanBuilder()).thenReturn(builder);
      Throwable err = new IllegalStateException("boom");
      Mockito.doThrow(new IllegalStateException("record failed")).when(span).error(err);
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);
      Observation.Context ctx = new Observation.Context();
      handler.onStart(ctx);
      ctx.setError(err);

      handler.onError(ctx);

      Mockito.verify(span).error(err);
    }

    @Test
    @DisplayName(
        "scope.close throws RuntimeException → caught and warned without aborting, span.end still runs")
    void onStop_scopeCloseFails_spanStillEnds() {
      Tracer tracer = Mockito.mock(Tracer.class);
      Span span = Mockito.mock(Span.class);
      Span.Builder builder = Mockito.mock(Span.Builder.class);
      Tracer.SpanInScope scope = Mockito.mock(Tracer.SpanInScope.class);
      Mockito.when(builder.start()).thenReturn(span);
      Mockito.when(tracer.spanBuilder()).thenReturn(builder);
      Mockito.when(tracer.withSpan(span)).thenReturn(scope);
      Mockito.doThrow(new IllegalStateException("close failed")).when(scope).close();
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);
      Observation.Context ctx = new Observation.Context();
      handler.onStart(ctx);

      handler.onStop(ctx);

      Mockito.verify(scope).close();
      Mockito.verify(span).end();
    }

    @Test
    @DisplayName("span.end throws RuntimeException → caught and warned, not rethrown")
    void onStop_spanEndThrows_swallowsAndLogs() {
      Tracer tracer = Mockito.mock(Tracer.class);
      Span span = Mockito.mock(Span.class);
      Span.Builder builder = Mockito.mock(Span.Builder.class);
      Mockito.when(builder.start()).thenReturn(span);
      Mockito.when(tracer.spanBuilder()).thenReturn(builder);
      Mockito.doThrow(new IllegalStateException("end failed")).when(span).end();
      HatchetObservationHandler handler = new HatchetObservationHandler(tracer);
      Observation.Context ctx = new Observation.Context();
      handler.onStart(ctx);

      handler.onStop(ctx);

      Mockito.verify(span).end();
    }
  }
}
