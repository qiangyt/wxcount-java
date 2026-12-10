/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.hatchet.dispatcher.DispatcherGrpc;
import com.hatchet.dispatcher.DispatcherProto;
import com.wxcount.hatchet.HatchetWorkerBootstrap;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.TraceContextPropagator;
import com.wxcount.hatchet.sdk.Workflow;
import io.grpc.ManagedChannel;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Rule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("HatchetWorkerBootstrap consumer-side OTel extract + step span integration")
class HatchetOtelE2ETest {

  @Rule
  public final io.grpc.testing.GrpcCleanupRule grpcCleanup = new io.grpc.testing.GrpcCleanupRule();

  private static final String ACTION_ID = "otel-test-action";

  private static final String PRODUCER_TRACEPARENT =
      "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01";

  private static final String PRODUCER_TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";

  private FakeServer fakeServer;
  private ManagedChannel channel;
  private HatchetWorkerBootstrap bootstrap;

  @BeforeEach
  void setup() throws IOException {
    fakeServer = new FakeServer();
    String serverName = "hatchet-otel-test-" + UUID.randomUUID();
    grpcCleanup.register(
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(fakeServer)
            .build()
            .start());
    channel =
        grpcCleanup.register(InProcessChannelBuilder.forName(serverName).directExecutor().build());
  }

  @AfterEach
  void teardown() {
    if (bootstrap != null) {
      bootstrap.close();
    }
  }

  @Test
  @Timeout(value = 10, unit = TimeUnit.SECONDS)
  @DisplayName(
      "received action with traceparent -> registry observation gets the producer's parent traceId")
  void actionWithTraceparent_shouldExtractAndPutParentInObservationContext() throws Exception {
    CapturingTracer tracer = new CapturingTracer();
    CapturingObservationRegistry registry = new CapturingObservationRegistry();
    TraceContextPropagator propagator =
        new TraceContextPropagator(tracer, new TraceparentPropagator());

    bootstrap = new HatchetWorkerBootstrap(channel);
    bootstrap.registerWorkflows(List.of(new TestBean()));
    bootstrap.setTraceContextPropagator(propagator);
    bootstrap.setObservationRegistry(registry);
    bootstrap.setHatchetObservationHandler(new HatchetObservationHandler(tracer));
    bootstrap.register("otel-worker", List.of(ACTION_ID), List.of());
    bootstrap.listenWithDispatcher();

    fakeServer.awaitListened();
    String metadata = "{\"traceparent\":\"" + PRODUCER_TRACEPARENT + "\"}";
    fakeServer.pushAction(ACTION_ID, "run-otel", "task-otel", "{}", metadata);

    assertThat(fakeServer.invoked.await(5, TimeUnit.SECONDS)).isTrue();
    bootstrap.stopListen().get(2, TimeUnit.SECONDS);

    assertThat(registry.capturedObservationNames)
        .as(
            "hatchet.step_run observation should be started, captured="
                + registry.capturedObservationNames)
        .contains("hatchet.step_run");

    assertThat(registry.lastCapturedParentTraceId)
        .as(
            "the hatchet.parent traceId in the observation context should equal the traceId injected by the producer")
        .isEqualTo(PRODUCER_TRACE_ID);
  }

  @Test
  @Timeout(value = 10, unit = TimeUnit.SECONDS)
  @DisplayName(
      "received action without traceparent -> dispatch still completes, extract goes no-parent")
  void actionWithoutTraceparent_shouldDispatchWithoutError() throws Exception {
    CapturingTracer tracer = new CapturingTracer();
    CapturingObservationRegistry registry = new CapturingObservationRegistry();
    TraceContextPropagator propagator =
        new TraceContextPropagator(tracer, new TraceparentPropagator());

    bootstrap = new HatchetWorkerBootstrap(channel);
    bootstrap.registerWorkflows(List.of(new TestBean()));
    bootstrap.setTraceContextPropagator(propagator);
    bootstrap.setObservationRegistry(registry);
    bootstrap.setHatchetObservationHandler(new HatchetObservationHandler(tracer));
    bootstrap.register("otel-worker", List.of(ACTION_ID), List.of());
    bootstrap.listenWithDispatcher();

    fakeServer.awaitListened();
    fakeServer.pushAction(ACTION_ID, "run-noop", "task-noop", "{}", "");

    assertThat(fakeServer.invoked.await(5, TimeUnit.SECONDS)).isTrue();
    bootstrap.stopListen().get(2, TimeUnit.SECONDS);
    assertThat(fakeServer.failedHandlerMessages).isEmpty();
    assertThat(registry.lastCapturedParentTraceId)
        .as("without traceparent the observation should not get a parent, handler no-op")
        .isNull();
  }

  @Test
  @Timeout(value = 10, unit = TimeUnit.SECONDS)
  @DisplayName("action.additionalMetadata is malformed JSON -> warn + dispatch completes normally")
  void actionWithMalformedJson_shouldLogWarnAndContinue() throws Exception {
    CapturingTracer tracer = new CapturingTracer();
    CapturingObservationRegistry registry = new CapturingObservationRegistry();
    TraceContextPropagator propagator =
        new TraceContextPropagator(tracer, new TraceparentPropagator());

    bootstrap = new HatchetWorkerBootstrap(channel);
    bootstrap.registerWorkflows(List.of(new TestBean()));
    bootstrap.setTraceContextPropagator(propagator);
    bootstrap.setObservationRegistry(registry);
    bootstrap.setHatchetObservationHandler(new HatchetObservationHandler(tracer));
    bootstrap.register("otel-worker", List.of(ACTION_ID), List.of());
    bootstrap.listenWithDispatcher();

    fakeServer.awaitListened();

    fakeServer.pushAction(ACTION_ID, "run-bad", "task-bad", "{}", "{not-json");

    assertThat(fakeServer.invoked.await(5, TimeUnit.SECONDS)).isTrue();
    bootstrap.stopListen().get(2, TimeUnit.SECONDS);
    assertThat(fakeServer.failedHandlerMessages).isEmpty();
    assertThat(registry.lastCapturedParentTraceId)
        .as("malformed JSON should not set a parent context (bootstrap falls back)")
        .isNull();
  }

  @Test
  @Timeout(value = 10, unit = TimeUnit.SECONDS)
  @DisplayName(
      "ObservationRegistry missing -> bootstrap does not start observation, dispatch completes normally")
  void noObservationRegistry_shouldDispatchWithoutObservation() throws Exception {
    CapturingTracer tracer = new CapturingTracer();
    TraceContextPropagator propagator =
        new TraceContextPropagator(tracer, new TraceparentPropagator());

    bootstrap = new HatchetWorkerBootstrap(channel);
    bootstrap.registerWorkflows(List.of(new TestBean()));
    bootstrap.setTraceContextPropagator(propagator);

    bootstrap.register("otel-worker", List.of(ACTION_ID), List.of());
    bootstrap.listenWithDispatcher();

    fakeServer.awaitListened();
    fakeServer.pushAction(ACTION_ID, "run-noop", "task-noop", "{}", "");

    assertThat(fakeServer.invoked.await(5, TimeUnit.SECONDS)).isTrue();
    bootstrap.stopListen().get(2, TimeUnit.SECONDS);

    assertThat(fakeServer.failedHandlerMessages).isEmpty();
  }

  @Test
  @Timeout(value = 10, unit = TimeUnit.SECONDS)
  @DisplayName(
      "Task 5: after handleAction the span is populated with workerId/workflowRunId/actionId, 4 core attributes")
  void handleAction_shouldPopulateHatchetAttributesOnSpan() throws Exception {

    TagCapturingTracer tagTracer = new TagCapturingTracer();
    CapturingObservationRegistry registry = new CapturingObservationRegistry();
    TraceContextPropagator propagator =
        new TraceContextPropagator(tagTracer, new TraceparentPropagator());

    HatchetObservationHandler handler = new HatchetObservationHandler(tagTracer);
    registry.addHandlerForTest(handler);

    bootstrap = new HatchetWorkerBootstrap(channel);
    bootstrap.registerWorkflows(List.of(new TestBean()));
    bootstrap.setTraceContextPropagator(propagator);
    bootstrap.setObservationRegistry(registry);
    bootstrap.setHatchetObservationHandler(handler);
    bootstrap.register("otel-worker", List.of(ACTION_ID), List.of());
    bootstrap.listenWithDispatcher();

    fakeServer.awaitListened();
    String metadata = "{\"traceparent\":\"" + PRODUCER_TRACEPARENT + "\"}";
    fakeServer.pushAction(ACTION_ID, "run-attr", "task-attr", "{}", metadata);

    assertThat(fakeServer.invoked.await(5, TimeUnit.SECONDS)).isTrue();
    bootstrap.stopListen().get(2, TimeUnit.SECONDS);

    assertThat(tagTracer.tags)
        .as("hatchet.* attributes should be attached to the span; actual=" + tagTracer.tags)
        .containsEntry(HatchetOtelAttributes.WORKER_ID, "worker-otel")
        .containsEntry(HatchetOtelAttributes.WORKFLOW_RUN_ID, "run-attr")
        .containsEntry(HatchetOtelAttributes.ACTION_ID, ACTION_ID)
        .containsEntry(HatchetOtelAttributes.JOB_ID, "job-otel")
        .containsEntry(HatchetOtelAttributes.JOB_RUN_ID, "job-run-otel")
        .containsEntry(HatchetOtelAttributes.TASK_ID, "task-id-otel")
        .containsEntry(HatchetOtelAttributes.TASK_RUN_EXTERNAL_ID, "task-attr");

    assertThat(tagTracer.tags)
        .as(
            "STEP_RUN_ID is missing in proto, bootstrap does not attach it; handler will not write it to the span")
        .doesNotContainKey(HatchetOtelAttributes.STEP_RUN_ID);
  }

  private static final class CapturingTracer implements Tracer {

    @Override
    public Span nextSpan() {
      throw new UnsupportedOperationException();
    }

    @Override
    public Span nextSpan(Span parent) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Tracer.SpanInScope withSpan(Span span) {
      throw new UnsupportedOperationException();
    }

    @Override
    public io.micrometer.tracing.ScopedSpan startScopedSpan(String name) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Span.Builder spanBuilder() {
      throw new UnsupportedOperationException(
          "e2e test uses noOp handler, registry has no OTel SDK injected; should go no-op and not call spanBuilder");
    }

    @Override
    public TraceContext.Builder traceContextBuilder() {
      throw new UnsupportedOperationException();
    }

    @Override
    public io.micrometer.tracing.CurrentTraceContext currentTraceContext() {
      throw new UnsupportedOperationException();
    }

    @Override
    public io.micrometer.tracing.SpanCustomizer currentSpanCustomizer() {
      throw new UnsupportedOperationException();
    }

    @Override
    public Span currentSpan() {
      return Span.NOOP;
    }

    @Override
    public java.util.Map<String, String> getAllBaggage() {
      return java.util.Map.of();
    }

    @Override
    public io.micrometer.tracing.Baggage getBaggage(String key) {
      return null;
    }

    @Override
    public io.micrometer.tracing.Baggage getBaggage(TraceContext tc, String key) {
      return null;
    }

    @Override
    public io.micrometer.tracing.Baggage createBaggage(String key) {
      return null;
    }

    @Override
    public io.micrometer.tracing.Baggage createBaggage(String key, String value) {
      return null;
    }
  }

  private static final class TraceparentPropagator
      implements io.micrometer.tracing.propagation.Propagator {

    @Override
    public List<String> fields() {
      return List.of("traceparent");
    }

    @Override
    public <C> void inject(TraceContext tc, C carrier, Setter<C> setter) {
      setter.set(carrier, "traceparent", "00-" + tc.traceId() + "-" + tc.spanId() + "-01");
    }

    @Override
    public <C> Span.Builder extract(C carrier, Getter<C> getter) {
      String raw = getter.get(carrier, "traceparent");
      if (raw == null) {
        return Span.Builder.NOOP;
      }
      String[] parts = raw.split("-");
      String traceId = parts[1];
      return new SimpleSpanBuilder(new SimpleTraceContextImpl(traceId));
    }
  }

  private static final class SimpleTraceContextImpl implements TraceContext {
    private final String tid;

    SimpleTraceContextImpl(String tid) {
      this.tid = tid;
    }

    @Override
    public String traceId() {
      return tid;
    }

    @Override
    public String parentId() {
      return null;
    }

    @Override
    public String spanId() {
      return "child";
    }

    @Override
    public Boolean sampled() {
      return Boolean.TRUE;
    }
  }

  private static final class DummySpan implements Span {
    private final TraceContext tc;

    DummySpan(TraceContext tc) {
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

  private static final class SimpleSpanBuilder implements Span.Builder {
    private final TraceContext tc;

    SimpleSpanBuilder(TraceContext tc) {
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

      return new DummySpan(tc);
    }
  }

  private static final class CapturingObservationRegistry implements ObservationRegistry {

    final List<String> capturedObservationNames = new CopyOnWriteArrayList<>();

    volatile String lastCapturedParentTraceId;

    private final ObservationConfig config = new ObservationConfig();
    private final ThreadLocal<Observation.Scope> currentScope = new ThreadLocal<>();

    CapturingObservationRegistry() {

      config.observationHandler(
          new ObservationHandler<Observation.Context>() {
            @Override
            public boolean supportsContext(Observation.Context context) {
              return true;
            }

            @Override
            public void onStart(Observation.Context context) {
              capturedObservationNames.add(context.getName());
              Object parent = context.get(HatchetObservationHandler.PARENT_CONTEXT_KEY);
              if (parent instanceof TraceContext tc) {
                lastCapturedParentTraceId = tc.traceId();
              }
            }
          });
    }

    void addHandlerForTest(ObservationHandler<Observation.Context> handler) {
      config.observationHandler(handler);
    }

    @Override
    public Observation getCurrentObservation() {
      return Observation.NOOP;
    }

    @Override
    public Observation.Scope getCurrentObservationScope() {
      return currentScope.get();
    }

    @Override
    public void setCurrentObservationScope(Observation.Scope scope) {
      currentScope.set(scope);
    }

    @Override
    public ObservationConfig observationConfig() {
      return config;
    }

    @Override
    public boolean isNoop() {
      return false;
    }
  }

  private static final class TagCapturingTracer implements Tracer {
    final java.util.Map<String, String> tags = new java.util.concurrent.ConcurrentHashMap<>();

    @Override
    public Span nextSpan() {
      throw new UnsupportedOperationException();
    }

    @Override
    public Span nextSpan(Span parent) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Tracer.SpanInScope withSpan(Span span) {
      throw new UnsupportedOperationException();
    }

    @Override
    public io.micrometer.tracing.ScopedSpan startScopedSpan(String name) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Span.Builder spanBuilder() {
      return new Span.Builder() {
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
          return new TagRecordingSpan(tags);
        }
      };
    }

    @Override
    public TraceContext.Builder traceContextBuilder() {
      throw new UnsupportedOperationException();
    }

    @Override
    public io.micrometer.tracing.CurrentTraceContext currentTraceContext() {
      throw new UnsupportedOperationException();
    }

    @Override
    public io.micrometer.tracing.SpanCustomizer currentSpanCustomizer() {
      throw new UnsupportedOperationException();
    }

    @Override
    public Span currentSpan() {
      return Span.NOOP;
    }

    @Override
    public java.util.Map<String, String> getAllBaggage() {
      return java.util.Map.of();
    }

    @Override
    public io.micrometer.tracing.Baggage getBaggage(String key) {
      return null;
    }

    @Override
    public io.micrometer.tracing.Baggage getBaggage(TraceContext tc, String key) {
      return null;
    }

    @Override
    public io.micrometer.tracing.Baggage createBaggage(String key) {
      return null;
    }

    @Override
    public io.micrometer.tracing.Baggage createBaggage(String key, String value) {
      return null;
    }
  }

  private static final class TagRecordingSpan implements Span {
    private final java.util.Map<String, String> tags;

    TagRecordingSpan(java.util.Map<String, String> tags) {
      this.tags = tags;
    }

    @Override
    public boolean isNoop() {
      return false;
    }

    @Override
    public TraceContext context() {
      return null;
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
      tags.put(k, v);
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

  @Workflow(name = "otel-test-workflow", version = "0.0.1")
  static final class TestBean {
    @Step(actionId = ACTION_ID, order = 1)
    public void handle(StepContext ctx) {

    }
  }

  private static final class FakeServer extends DispatcherGrpc.DispatcherImplBase {

    final CountDownLatch invoked = new CountDownLatch(1);
    final List<String> failedHandlerMessages =
        java.util.Collections.synchronizedList(new java.util.ArrayList<>());
    private final AtomicReference<StreamObserver<DispatcherProto.AssignedAction>> listenLatch =
        new AtomicReference<>();
    private final CountDownLatch listenedLatch = new CountDownLatch(1);

    @Override
    public void register(
        DispatcherProto.WorkerRegisterRequest request,
        StreamObserver<DispatcherProto.WorkerRegisterResponse> responseObserver) {
      responseObserver.onNext(
          DispatcherProto.WorkerRegisterResponse.newBuilder()
              .setWorkerId("worker-otel")
              .setTenantId("tenant-otel")
              .setWorkerName(request.getWorkerName())
              .build());
      responseObserver.onCompleted();
    }

    @Override
    public void listen(
        DispatcherProto.WorkerListenRequest request,
        StreamObserver<DispatcherProto.AssignedAction> responseObserver) {
      listenLatch.set(responseObserver);
      listenedLatch.countDown();
    }

    void awaitListened() throws InterruptedException {
      listenedLatch.await(5, TimeUnit.SECONDS);
    }

    @Override
    public void sendStepActionEvent(
        DispatcherProto.StepActionEvent request,
        StreamObserver<DispatcherProto.ActionEventResponse> responseObserver) {
      if (request.getEventType() == DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_FAILED) {
        failedHandlerMessages.add(request.getEventPayload());
      } else if (request.getEventType()
          == DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_COMPLETED) {
        invoked.countDown();
      }
      responseObserver.onNext(DispatcherProto.ActionEventResponse.newBuilder().build());
      responseObserver.onCompleted();
    }

    void pushAction(String actionId, String runId, String taskRunId, String payload, String meta) {
      StreamObserver<DispatcherProto.AssignedAction> obs = listenLatch.get();
      if (obs == null) {
        throw new IllegalStateException("listen not yet called by client");
      }
      obs.onNext(
          DispatcherProto.AssignedAction.newBuilder()
              .setActionId(actionId)
              .setWorkflowRunId(runId)
              .setTaskRunExternalId(taskRunId)
              .setActionPayload(payload)
              .setAdditionalMetadata(meta)
              .setActionType(DispatcherProto.ActionType.START_STEP_RUN)
              .setTenantId("tenant-otel")
              .setJobId("job-otel")
              .setJobRunId("job-run-otel")
              .setTaskId("task-id-otel")
              .build());
    }
  }
}
