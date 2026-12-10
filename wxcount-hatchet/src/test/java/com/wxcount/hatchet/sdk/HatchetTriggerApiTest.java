/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.hatchet.v1.shared.trigger.TriggerProto.TriggerWorkflowRequest;
import com.hatchet.v1.workflows.AdminServiceGrpc;
import com.hatchet.v1.workflows.AdminServiceGrpc.AdminServiceImplBase;
import com.hatchet.v1.workflows.V1WorkflowsProto.CancelTasksRequest;
import com.hatchet.v1.workflows.V1WorkflowsProto.CancelTasksResponse;
import com.hatchet.v1.workflows.V1WorkflowsProto.GetRunDetailsRequest;
import com.hatchet.v1.workflows.V1WorkflowsProto.GetRunDetailsResponse;
import com.hatchet.workflows.WorkflowServiceGrpc;
import com.hatchet.workflows.WorkflowServiceGrpc.WorkflowServiceImplBase;
import com.hatchet.workflows.WorkflowsProto.ScheduleWorkflowRequest;
import com.hatchet.workflows.WorkflowsProto.ScheduledWorkflow;
import com.hatchet.workflows.WorkflowsProto.TriggerWorkflowResponse;
import com.hatchet.workflows.WorkflowsProto.WorkflowVersion;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;

class HatchetTriggerApiTest {

  private Server server;
  private FakeEngine fakeEngine;
  private HatchetClient client;
  private String serverName;

  @BeforeEach
  void setUp() throws IOException {
    fakeEngine = new FakeEngine();
    serverName = InProcessServerBuilder.generateName();
    server =
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(fakeEngine.workflowService)
            .addService(fakeEngine.adminService)
            .build()
            .start();
    client =
        new HatchetClient(
            WorkflowServiceGrpc.newBlockingV2Stub(
                InProcessChannelBuilder.forName(serverName).directExecutor().build()),
            AdminServiceGrpc.newBlockingV2Stub(
                InProcessChannelBuilder.forName(serverName).directExecutor().build()),
            new PojoStructMapper());
  }

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.shutdownNow();
    }
  }

  @Test
  void trigger_withInputPojo_runShouldReturnRunIdAndCaptureRequest() {
    fakeEngine.triggeredRunId = "run-aaa-001";

    String runId =
        client.trigger(SampleWorkflow.class).withInput(new SampleInput("tenant-001", 42L)).run();

    assertThat(runId).isEqualTo("run-aaa-001");
    assertThat(fakeEngine.capturedTriggerName).isEqualTo("sample");
    assertThat(fakeEngine.capturedTriggerInput)
        .contains("\"tenantCode\":\"tenant-001\"")
        .contains("\"docId\":42");
  }

  @Test
  void trigger_withInputPojo_scheduleAtShouldReturnScheduleId() {
    fakeEngine.scheduledRunIds = List.of("sched-bb-002");

    String scheduleId =
        client
            .trigger(SampleWorkflow.class)
            .withInput(new SampleInput("tenant-001", 42L))
            .scheduleAt(Instant.now().plusSeconds(60));

    assertThat(scheduleId).isEqualTo("sched-bb-002");
    assertThat(fakeEngine.capturedScheduleName).isEqualTo("sample");
    assertThat(fakeEngine.capturedScheduleInput).contains("\"tenantCode\":\"tenant-001\"");
    assertThat(fakeEngine.capturedScheduleCount).isEqualTo(1);
  }

  @Test
  void getStatus_shouldReturnSdkEnumMappedFromProto() {
    fakeEngine.fakeStatus = HatchetRunStatus.COMPLETED;

    HatchetRunStatus status = client.getStatus("run-aaa-001");

    assertThat(status).isEqualTo(HatchetRunStatus.COMPLETED);
    assertThat(fakeEngine.capturedGetRunDetailsExternalId).isEqualTo("run-aaa-001");
  }

  @Test
  void cancel_shouldCallAdminServiceWithExternalId() {
    client.cancel("run-aaa-001");

    assertThat(fakeEngine.capturedCancelExternalIds).containsExactly("run-aaa-001");
  }

  @Test
  void trigger_apiShouldExposeOnlyPojoTypes() {
    fakeEngine.triggeredRunId = "run-aaa-999";

    TriggerBuilder builder =
        client.trigger(SampleWorkflow.class).withInput(new SampleInput("t", 1L));

    assertThat(client.getClass().getName()).startsWith("com.wxcount.hatchet.sdk.");
    assertThat(builder.getClass().getName()).startsWith("com.wxcount.hatchet.sdk.");
  }

  @Test
  void trigger_withCircularPojo_shouldThrowBeforeRpc() {
    CyclicalInput a = new CyclicalInput("a");
    a.setOther(a);

    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> client.trigger(SampleWorkflow.class).withInput(a).run())
        .isInstanceOf(HatchetMappingException.class);

    assertThat(fakeEngine.capturedTriggerName).isNull();
  }

  @Nested
  @DisplayName("TriggerBuilder.run() traceparent injection")
  class TraceparentInjection {

    @Test
    @DisplayName(
        "with active span -> request.additionalMetadata = JSON {\"traceparent\":\"00-...\"}")
    void run_withActiveSpan_shouldInjectTraceparentJson() {
      fakeEngine.triggeredRunId = "run-tp-001";
      Tracer tracer =
          TraceparentTestSupport.mockTracerWithCurrent(
              "0af7651916cd43dd8448eb211c80319c", "b7ad6b7169203331", true);
      TraceContextPropagator tcp =
          new TraceContextPropagator(tracer, new TraceparentTestSupport.W3CPropagator());
      replaceClient(tcp);

      String runId = client.trigger(SampleWorkflow.class).withInput(new SampleInput("t", 1L)).run();

      assertThat(runId).isEqualTo("run-tp-001");
      assertThat(fakeEngine.capturedTriggerAdditionalMetadata)
          .isEqualTo(
              "{\"traceparent\":\"00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01\"}");
    }

    @Test
    @DisplayName("no active span (noop) -> request.additionalMetadata is empty string")
    void run_withNoActiveSpan_shouldSetEmptyAdditionalMetadata() {
      fakeEngine.triggeredRunId = "run-tp-002";
      Tracer tracer = TraceparentTestSupport.mockTracerNoSpan();
      TraceContextPropagator tcp =
          new TraceContextPropagator(tracer, new TraceparentTestSupport.W3CPropagator());
      replaceClient(tcp);

      String runId = client.trigger(SampleWorkflow.class).withInput(new SampleInput("t", 2L)).run();

      assertThat(runId).isEqualTo("run-tp-002");
      assertThat(fakeEngine.capturedTriggerAdditionalMetadata).isEmpty();
    }

    @Test
    @DisplayName(
        "HatchetClient without TraceContextPropagator injected -> no-op degradation (no error, empty metadata)")
    void run_withoutTraceContextPropagator_shouldNoOp() {
      fakeEngine.triggeredRunId = "run-tp-003";

      String runId = client.trigger(SampleWorkflow.class).withInput(new SampleInput("t", 3L)).run();

      assertThat(runId).isEqualTo("run-tp-003");
      assertThat(fakeEngine.capturedTriggerAdditionalMetadata).isEmpty();
    }
  }

  private void replaceClient(TraceContextPropagator tcp) {
    this.client =
        new HatchetClient(
            WorkflowServiceGrpc.newBlockingV2Stub(
                InProcessChannelBuilder.forName(serverName).directExecutor().build()),
            AdminServiceGrpc.newBlockingV2Stub(
                InProcessChannelBuilder.forName(serverName).directExecutor().build()),
            new PojoStructMapper(),
            null,
            null,
            tcp);
  }

  @Workflow(name = "sample", version = "v1")
  static final class SampleWorkflow {

    @Step(actionId = "sample:parse", order = 1)
    public void parse(StepContext ctx) {}
  }

  record SampleInput(String tenantCode, Long docId) {}

  static final class CyclicalInput {
    private final String name;
    private CyclicalInput other;

    CyclicalInput(String name) {
      this.name = name;
    }

    public String getName() {
      return name;
    }

    public CyclicalInput getOther() {
      return other;
    }

    public void setOther(CyclicalInput other) {
      this.other = other;
    }
  }

  final class FakeEngine {

    final WorkflowServiceImpl workflowService = new WorkflowServiceImpl();
    final AdminServiceImpl adminService = new AdminServiceImpl();

    String capturedTriggerName;
    String capturedTriggerInput;
    String capturedTriggerAdditionalMetadata;
    String triggeredRunId = "";

    String capturedScheduleName;
    String capturedScheduleInput;
    int capturedScheduleCount;
    List<String> scheduledRunIds = List.of();

    String capturedGetRunDetailsExternalId;
    HatchetRunStatus fakeStatus = HatchetRunStatus.QUEUED;
    final List<String> capturedCancelExternalIds = new ArrayList<>();
  }

  final class WorkflowServiceImpl extends WorkflowServiceImplBase {
    @Override
    public void triggerWorkflow(
        TriggerWorkflowRequest request, StreamObserver<TriggerWorkflowResponse> resp) {
      fakeEngine.capturedTriggerName = request.getName();
      fakeEngine.capturedTriggerInput = request.getInput();
      fakeEngine.capturedTriggerAdditionalMetadata = request.getAdditionalMetadata();
      resp.onNext(
          TriggerWorkflowResponse.newBuilder().setWorkflowRunId(fakeEngine.triggeredRunId).build());
      resp.onCompleted();
    }

    @Override
    public void scheduleWorkflow(
        ScheduleWorkflowRequest request, StreamObserver<WorkflowVersion> resp) {
      fakeEngine.capturedScheduleName = request.getName();
      fakeEngine.capturedScheduleInput = request.getInput();
      fakeEngine.capturedScheduleCount = request.getSchedulesCount();
      WorkflowVersion.Builder builder = WorkflowVersion.newBuilder();
      for (String id : fakeEngine.scheduledRunIds) {
        builder.addScheduledWorkflows(ScheduledWorkflow.newBuilder().setId(id).build());
      }
      resp.onNext(builder.build());
      resp.onCompleted();
    }
  }

  final class AdminServiceImpl extends AdminServiceImplBase {
    @Override
    public void getRunDetails(
        GetRunDetailsRequest request, StreamObserver<GetRunDetailsResponse> resp) {
      fakeEngine.capturedGetRunDetailsExternalId = request.getExternalId();
      resp.onNext(
          GetRunDetailsResponse.newBuilder().setStatus(mapToProto(fakeEngine.fakeStatus)).build());
      resp.onCompleted();
    }

    @Override
    public void cancelTasks(CancelTasksRequest request, StreamObserver<CancelTasksResponse> resp) {
      request.getExternalIdsList().forEach(id -> fakeEngine.capturedCancelExternalIds.add(id));
      resp.onNext(CancelTasksResponse.newBuilder().build());
      resp.onCompleted();
    }

    @Override
    public void triggerWorkflowRun(
        com.hatchet.v1.workflows.V1WorkflowsProto.TriggerWorkflowRunRequest request,
        StreamObserver<com.hatchet.v1.workflows.V1WorkflowsProto.TriggerWorkflowRunResponse> resp) {
      fakeEngine.capturedTriggerName = request.getWorkflowName();

      fakeEngine.capturedTriggerInput =
          request.getInput().isEmpty() ? null : request.getInput().toStringUtf8();

      if (!request.getAdditionalMetadata().isEmpty()) {
        fakeEngine.capturedTriggerAdditionalMetadata =
            request.getAdditionalMetadata().toStringUtf8();
      } else {
        fakeEngine.capturedTriggerAdditionalMetadata = "";
      }

      resp.onNext(
          com.hatchet.v1.workflows.V1WorkflowsProto.TriggerWorkflowRunResponse.newBuilder()
              .setExternalId(fakeEngine.triggeredRunId)
              .build());
      resp.onCompleted();
    }

    private com.hatchet.v1.workflows.V1WorkflowsProto.RunStatus mapToProto(
        HatchetRunStatus status) {
      return switch (status) {
        case QUEUED -> com.hatchet.v1.workflows.V1WorkflowsProto.RunStatus.QUEUED;
        case RUNNING -> com.hatchet.v1.workflows.V1WorkflowsProto.RunStatus.RUNNING;
        case COMPLETED -> com.hatchet.v1.workflows.V1WorkflowsProto.RunStatus.COMPLETED;
        case FAILED -> com.hatchet.v1.workflows.V1WorkflowsProto.RunStatus.FAILED;
        case CANCELLED -> com.hatchet.v1.workflows.V1WorkflowsProto.RunStatus.CANCELLED;
        case EVICTED -> com.hatchet.v1.workflows.V1WorkflowsProto.RunStatus.EVICTED;
      };
    }
  }

  static final class TraceparentTestSupport {

    static Tracer mockTracerWithCurrent(String traceId, String spanId, boolean sampled) {
      Tracer t = Mockito.mock(Tracer.class);
      Mockito.when(t.currentSpan()).thenReturn(simpleSpan(traceId, spanId, sampled));
      return t;
    }

    static Tracer mockTracerNoSpan() {
      Tracer t = Mockito.mock(Tracer.class);
      Mockito.when(t.currentSpan()).thenReturn(Span.NOOP);
      return t;
    }

    static Span simpleSpan(String traceId, String spanId, boolean sampled) {
      return new SimpleSpan(new SimpleTraceContext(traceId, spanId, sampled));
    }

    static Span.Builder builder(String traceId, String spanId, boolean sampled) {
      return new FromTraceContextSpanBuilder(new SimpleTraceContext(traceId, spanId, sampled));
    }

    static Span.Builder noopBuilder() {
      return EmptyTraceSpanBuilder.INSTANCE;
    }

    static final class W3CPropagator implements Propagator {
      static final String TRACEPARENT = "traceparent";

      @Override
      public List<String> fields() {
        return List.of(TRACEPARENT);
      }

      @Override
      public <C> void inject(TraceContext tc, C carrier, Setter<C> setter) {
        String flags = Boolean.TRUE.equals(tc.sampled()) ? "01" : "00";
        setter.set(carrier, TRACEPARENT, "00-" + tc.traceId() + "-" + tc.spanId() + "-" + flags);
      }

      @Override
      public <C> Span.Builder extract(C carrier, Getter<C> getter) {
        String raw = getter.get(carrier, TRACEPARENT);
        if (raw == null) {
          return TraceparentTestSupport.noopBuilder();
        }
        String[] parts = raw.split("-");
        return TraceparentTestSupport.builder(parts[1], parts[2], "01".equals(parts[3]));
      }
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
}
