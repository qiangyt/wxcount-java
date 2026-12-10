/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.hatchet.v1.shared.trigger.TriggerProto.TriggerWorkflowRequest;
import com.hatchet.v1.workflows.AdminServiceGrpc;
import com.hatchet.v1.workflows.AdminServiceGrpc.AdminServiceImplBase;
import com.hatchet.v1.workflows.V1WorkflowsProto.GetRunDetailsRequest;
import com.hatchet.v1.workflows.V1WorkflowsProto.GetRunDetailsResponse;
import com.hatchet.v1.workflows.V1WorkflowsProto.RunStatus;
import com.hatchet.v1.workflows.V1WorkflowsProto.TaskRunDetail;
import com.hatchet.workflows.WorkflowServiceGrpc;
import com.hatchet.workflows.WorkflowServiceGrpc.WorkflowServiceImplBase;
import com.hatchet.workflows.WorkflowsProto.BulkTriggerWorkflowRequest;
import com.hatchet.workflows.WorkflowsProto.BulkTriggerWorkflowResponse;
import com.hatchet.workflows.WorkflowsProto.TriggerWorkflowResponse;
import com.wxcount.hatchet.sdk.Action;
import com.wxcount.hatchet.sdk.DurableContext;
import com.wxcount.hatchet.sdk.FakeDurableWaitChannel;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetChildAggregateException;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.PojoStructMapper;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.TraceContextPropagator;
import com.wxcount.hatchet.sdk.Workflow;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChildSpawnerTest {

  private Server server;
  private FakeEngine fakeEngine;
  private ChildSpawner spawner;
  private PojoStructMapper mapper;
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

    mapper = new PojoStructMapper();
    spawner =
        new ChildSpawner(
            WorkflowServiceGrpc.newBlockingV2Stub(
                InProcessChannelBuilder.forName(serverName).directExecutor().build()),
            AdminServiceGrpc.newBlockingV2Stub(
                InProcessChannelBuilder.forName(serverName).directExecutor().build()),
            mapper,
            10L);
  }

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.shutdownNow();
    }
  }

  @Test
  void spawnChild_shouldTriggerWorkflowWithCorrectFieldsAndReturnOutput() {
    String childRunId = "child-run-001";
    fakeEngine.nextTriggerRunId = childRunId;
    fakeEngine.nextRunDetails =
        buildDoneResponse("{\"result\":\"ok\"}", RunStatus.COMPLETED, false);

    ChildOutput result =
        spawner.spawnChild(
            ChildWorkflow.class,
            new ChildInput("tenant-001"),
            ChildOutput.class,
            "parent-run-001",
            "parent-task-001",
            0);

    assertThat(result.result()).isEqualTo("ok");
    assertThat(fakeEngine.capturedTriggerName).isEqualTo("child_workflow");
    assertThat(fakeEngine.capturedTriggerInput).contains("\"tenantCode\":\"tenant-001\"");
    assertThat(fakeEngine.capturedTriggerParentId).isEqualTo("parent-run-001");
    assertThat(fakeEngine.capturedTriggerParentTaskRunExternalId).isEqualTo("parent-task-001");
    assertThat(fakeEngine.capturedTriggerChildKey).isNotNull();
  }

  @Test
  void spawnChild_sameTaskRunAndSequence_shouldProduceSameChildKey() {
    fakeEngine.nextTriggerRunId = "child-run-002";
    fakeEngine.nextRunDetails = buildDoneResponse("{}", RunStatus.COMPLETED, false);

    spawner.spawnChild(
        ChildWorkflow.class,
        new ChildInput("a"),
        ChildOutput.class,
        "parent-run-001",
        "parent-task-001",
        0);
    String key1 = fakeEngine.capturedTriggerChildKey;

    spawner.spawnChild(
        ChildWorkflow.class,
        new ChildInput("b"),
        ChildOutput.class,
        "parent-run-001",
        "parent-task-001",
        0);
    String key2 = fakeEngine.capturedTriggerChildKey;

    assertThat(key1).isEqualTo(key2);
  }

  @Test
  void spawnChild_differentSequence_shouldProduceDifferentChildKey() {
    fakeEngine.nextTriggerRunId = "child-run-003";
    fakeEngine.nextRunDetails = buildDoneResponse("{}", RunStatus.COMPLETED, false);

    spawner.spawnChild(
        ChildWorkflow.class,
        new ChildInput("a"),
        ChildOutput.class,
        "parent-run-001",
        "parent-task-001",
        0);
    String key1 = fakeEngine.capturedTriggerChildKey;

    fakeEngine.nextTriggerRunId = "child-run-004";
    fakeEngine.nextRunDetails = buildDoneResponse("{}", RunStatus.COMPLETED, false);

    spawner.spawnChild(
        ChildWorkflow.class,
        new ChildInput("a"),
        ChildOutput.class,
        "parent-run-001",
        "parent-task-001",
        1);
    String key2 = fakeEngine.capturedTriggerChildKey;

    assertThat(key1).isNotEqualTo(key2);
  }

  @Test
  void spawnChild_differentTaskRunExternalId_shouldProduceDifferentChildKey() {
    fakeEngine.nextTriggerRunId = "child-run-005";
    fakeEngine.nextRunDetails = buildDoneResponse("{}", RunStatus.COMPLETED, false);

    spawner.spawnChild(
        ChildWorkflow.class,
        new ChildInput("a"),
        ChildOutput.class,
        "parent-run-001",
        "parent-task-001",
        0);
    String key1 = fakeEngine.capturedTriggerChildKey;

    fakeEngine.nextTriggerRunId = "child-run-006";
    fakeEngine.nextRunDetails = buildDoneResponse("{}", RunStatus.COMPLETED, false);

    spawner.spawnChild(
        ChildWorkflow.class,
        new ChildInput("a"),
        ChildOutput.class,
        "parent-run-001",
        "parent-task-002",
        0);
    String key2 = fakeEngine.capturedTriggerChildKey;

    assertThat(key1).isNotEqualTo(key2);
  }

  @Test
  void runMany_shouldBulkTriggerWithCorrectOrderAndIndices() {
    fakeEngine.nextBulkRunIds = List.of("child-run-010", "child-run-011", "child-run-012");
    fakeEngine.nextRunDetailsMap =
        java.util.Map.of(
            "child-run-010",
            buildDoneResponse("{\"result\":\"first\"}", RunStatus.COMPLETED, false),
            "child-run-011",
            buildDoneResponse("{\"result\":\"second\"}", RunStatus.COMPLETED, false),
            "child-run-012",
            buildDoneResponse("{\"result\":\"third\"}", RunStatus.COMPLETED, false));

    List<ChildInput> inputs =
        List.of(
            new ChildInput("tenant-001"),
            new ChildInput("tenant-002"),
            new ChildInput("tenant-003"));

    List<ChildOutput> results =
        spawner.runMany(
            ChildWorkflow.class, inputs, ChildOutput.class, "parent-run-002", "parent-task-002");

    assertThat(results).hasSize(3);
    assertThat(results.get(0).result()).isEqualTo("first");
    assertThat(results.get(1).result()).isEqualTo("second");
    assertThat(results.get(2).result()).isEqualTo("third");

    assertThat(fakeEngine.capturedBulkRequests).hasSize(1);
    List<TriggerWorkflowRequest> requests =
        fakeEngine.capturedBulkRequests.get(0).getWorkflowsList();
    assertThat(requests).hasSize(3);
    assertThat(requests.get(0).getChildIndex()).isEqualTo(0);
    assertThat(requests.get(1).getChildIndex()).isEqualTo(1);
    assertThat(requests.get(2).getChildIndex()).isEqualTo(2);
    assertThat(requests.get(0).getName()).isEqualTo("child_workflow");
    assertThat(requests.get(1).getName()).isEqualTo("child_workflow");
    assertThat(requests.get(2).getName()).isEqualTo("child_workflow");
  }

  @Test
  void runMany_partialFailure_shouldThrowAggregateExceptionWithSuccessesAndFailures() {
    fakeEngine.nextBulkRunIds = List.of("child-run-020", "child-run-021");
    fakeEngine.nextRunDetailsMap =
        java.util.Map.of(
            "child-run-020",
            buildDoneResponse("{\"result\":\"ok\"}", RunStatus.COMPLETED, false),
            "child-run-021",
            buildFailedResponse("child task failed", false));

    List<ChildInput> inputs = List.of(new ChildInput("tenant-001"), new ChildInput("tenant-002"));

    assertThatThrownBy(
            () ->
                spawner.runMany(
                    ChildWorkflow.class,
                    inputs,
                    ChildOutput.class,
                    "parent-run-003",
                    "parent-task-003"))
        .isInstanceOf(HatchetChildAggregateException.class)
        .satisfies(
            ex -> {
              HatchetChildAggregateException agg = (HatchetChildAggregateException) ex;
              assertThat(agg.successes()).hasSize(1);
              assertThat(((ChildOutput) agg.successes().get(0)).result()).isEqualTo("ok");
              assertThat(agg.failures()).hasSize(1);
              HatchetChildAggregateException.ChildFailure failure = agg.failures().get(0);
              assertThat(failure.inputIndex()).isEqualTo(1);
              assertThat(failure.workflowRunId()).isEqualTo("child-run-021");
              assertThat(failure.errorMessage()).contains("child task failed");
              assertThat(failure.cause()).isInstanceOf(HatchetStateException.class);
            });
  }

  @Test
  void spawnChild_multiTaskChild_shouldThrowHatchetStateException() {
    fakeEngine.nextTriggerRunId = "child-run-030";
    fakeEngine.nextRunDetails = buildMultiTaskResponse();

    assertThatThrownBy(
            () ->
                spawner.spawnChild(
                    ChildWorkflow.class,
                    new ChildInput("a"),
                    ChildOutput.class,
                    "parent-run-004",
                    "parent-task-004",
                    0))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("multi-task child");
  }

  @Test
  void spawnChild_childFailed_shouldThrowExceptionWithError() {
    fakeEngine.nextTriggerRunId = "child-run-031";
    fakeEngine.nextRunDetails = buildFailedResponse("division by zero", false);

    assertThatThrownBy(
            () ->
                spawner.spawnChild(
                    ChildWorkflow.class,
                    new ChildInput("a"),
                    ChildOutput.class,
                    "parent-run-005",
                    "parent-task-005",
                    0))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("division by zero");
  }

  @Test
  void spawnChild_evicted_shouldThrowHatchetStateException() {
    fakeEngine.nextTriggerRunId = "child-run-032";
    fakeEngine.nextRunDetails = buildDoneResponse("{}", RunStatus.COMPLETED, true);

    assertThatThrownBy(
            () ->
                spawner.spawnChild(
                    ChildWorkflow.class,
                    new ChildInput("a"),
                    ChildOutput.class,
                    "parent-run-006",
                    "parent-task-006",
                    0))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("evicted");
  }

  @Test
  void spawnChild_nullChildWorkflowClass_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(
            () ->
                spawner.spawnChild(
                    null,
                    new ChildInput("a"),
                    ChildOutput.class,
                    "parent-run-001",
                    "parent-task-001",
                    0))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("childWorkflowClass");
  }

  @Test
  void spawnChild_nullInput_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(
            () ->
                spawner.spawnChild(
                    ChildWorkflow.class,
                    null,
                    ChildOutput.class,
                    "parent-run-001",
                    "parent-task-001",
                    0))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("input");
  }

  @Test
  void spawnChild_nullOutputClass_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(
            () ->
                spawner.spawnChild(
                    ChildWorkflow.class,
                    new ChildInput("a"),
                    null,
                    "parent-run-001",
                    "parent-task-001",
                    0))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("outputClass");
  }

  @Test
  void spawnChild_nullParentWorkflowRunId_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(
            () ->
                spawner.spawnChild(
                    ChildWorkflow.class,
                    new ChildInput("a"),
                    ChildOutput.class,
                    null,
                    "parent-task-001",
                    0))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("parentWorkflowRunId");
  }

  @Test
  void spawnChild_nullParentTaskRunExternalId_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(
            () ->
                spawner.spawnChild(
                    ChildWorkflow.class,
                    new ChildInput("a"),
                    ChildOutput.class,
                    "parent-run-001",
                    null,
                    0))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("parentTaskRunExternalId");
  }

  @Test
  void runMany_nullChildWorkflowClass_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(
            () ->
                spawner.runMany(
                    null,
                    List.of(new ChildInput("a")),
                    ChildOutput.class,
                    "parent-run-001",
                    "parent-task-001"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("childWorkflowClass");
  }

  @Test
  void runMany_nullInputs_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(
            () ->
                spawner.runMany(
                    ChildWorkflow.class,
                    null,
                    ChildOutput.class,
                    "parent-run-001",
                    "parent-task-001"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("inputs");
  }

  @Test
  void runMany_nullOutputClass_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(
            () ->
                spawner.runMany(
                    ChildWorkflow.class,
                    List.of(new ChildInput("a")),
                    null,
                    "parent-run-001",
                    "parent-task-001"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("outputClass");
  }

  @Test
  void runMany_nullParentWorkflowRunId_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(
            () ->
                spawner.runMany(
                    ChildWorkflow.class,
                    List.of(new ChildInput("a")),
                    ChildOutput.class,
                    null,
                    "parent-task-001"))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("parentWorkflowRunId");
  }

  @Test
  void runMany_nullParentTaskRunExternalId_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(
            () ->
                spawner.runMany(
                    ChildWorkflow.class,
                    List.of(new ChildInput("a")),
                    ChildOutput.class,
                    "parent-run-001",
                    null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("parentTaskRunExternalId");
  }

  @Test
  void stepContext_spawnChild_shouldThrowHatchetStateException() {
    Action action = new Action("action-1", "run-1", "task-1", "{}");
    StepContext stepCtx =
        new StepContext(action, mapper, new java.util.HashMap<>(), new java.util.HashMap<>());

    assertThatThrownBy(
            () -> stepCtx.spawnChild(ChildWorkflow.class, new ChildInput("a"), ChildOutput.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining(
            "Hatchet officially recommends spawning children only from durable tasks");
  }

  @Test
  void durableContext_spawnChild_withoutChildSpawner_shouldThrowHatchetStateException() {
    Action action = new Action("action-1", "run-1", "task-1", "{}");
    StepContext stepCtx =
        new StepContext(action, mapper, new java.util.HashMap<>(), new java.util.HashMap<>());
    FakeDurableWaitChannel fakeChannel = new FakeDurableWaitChannel();
    DurableContext ctx = new DurableContext(stepCtx, fakeChannel, false);

    assertThatThrownBy(
            () -> ctx.spawnChild(ChildWorkflow.class, new ChildInput("a"), ChildOutput.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("durable environment not configured for spawning children");
  }

  @Test
  void durableContext_runMany_withoutChildSpawner_shouldThrowHatchetStateException() {
    Action action = new Action("action-1", "run-1", "task-1", "{}");
    StepContext stepCtx =
        new StepContext(action, mapper, new java.util.HashMap<>(), new java.util.HashMap<>());
    FakeDurableWaitChannel fakeChannel = new FakeDurableWaitChannel();
    DurableContext ctx = new DurableContext(stepCtx, fakeChannel, false);

    assertThatThrownBy(
            () -> ctx.runMany(ChildWorkflow.class, List.of(new ChildInput("a")), ChildOutput.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("durable environment not configured for spawning children");
  }

  @Test
  void pollUntilDone_shouldUseBoundedExponentialBackoff() throws Exception {

    String serverName = InProcessServerBuilder.generateName();
    BackoffFakeEngine backoffEngine = new BackoffFakeEngine(3);
    Server backoffServer =
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(backoffEngine.workflowService)
            .addService(backoffEngine.adminService)
            .build()
            .start();
    try {
      IntervalRecordingSpawner recordingSpawner =
          new IntervalRecordingSpawner(
              WorkflowServiceGrpc.newBlockingV2Stub(
                  InProcessChannelBuilder.forName(serverName).directExecutor().build()),
              AdminServiceGrpc.newBlockingV2Stub(
                  InProcessChannelBuilder.forName(serverName).directExecutor().build()),
              mapper,
              10L);

      recordingSpawner.spawnChild(
          ChildWorkflow.class,
          new ChildInput("a"),
          ChildOutput.class,
          "parent-run-backoff",
          "parent-task-backoff",
          0);

      List<Long> intervals = recordingSpawner.getSleepIntervals();
      assertThat(intervals).hasSize(3);

      assertThat(intervals.get(0)).isEqualTo(10L);
      assertThat(intervals.get(1)).isEqualTo(20L);
      assertThat(intervals.get(2)).isEqualTo(40L);
    } finally {
      backoffServer.shutdownNow();
    }
  }

  @Test
  void pollUntilDone_shouldCapAtMaxBackoff() throws Exception {
    String serverName = InProcessServerBuilder.generateName();
    BackoffFakeEngine backoffEngine = new BackoffFakeEngine(4);
    Server backoffServer =
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(backoffEngine.workflowService)
            .addService(backoffEngine.adminService)
            .build()
            .start();
    try {
      IntervalRecordingSpawner recordingSpawner =
          new IntervalRecordingSpawner(
              WorkflowServiceGrpc.newBlockingV2Stub(
                  InProcessChannelBuilder.forName(serverName).directExecutor().build()),
              AdminServiceGrpc.newBlockingV2Stub(
                  InProcessChannelBuilder.forName(serverName).directExecutor().build()),
              mapper,
              3000L);

      recordingSpawner.spawnChild(
          ChildWorkflow.class,
          new ChildInput("a"),
          ChildOutput.class,
          "parent-run-cap",
          "parent-task-cap",
          0);

      List<Long> intervals = recordingSpawner.getSleepIntervals();
      assertThat(intervals).hasSize(4);

      assertThat(intervals.get(0)).isEqualTo(3000L);
      assertThat(intervals.get(1)).isEqualTo(5000L);
      assertThat(intervals.get(2)).isEqualTo(5000L);
      assertThat(intervals.get(3)).isEqualTo(5000L);
    } finally {
      backoffServer.shutdownNow();
    }
  }

  static final class IntervalRecordingSpawner extends ChildSpawner {

    private final List<Long> sleepIntervals = new ArrayList<>();

    IntervalRecordingSpawner(
        WorkflowServiceGrpc.WorkflowServiceBlockingV2Stub workflowStub,
        AdminServiceGrpc.AdminServiceBlockingV2Stub adminStub,
        PojoStructMapper mapper,
        long pollIntervalMs) {
      super(workflowStub, adminStub, mapper, pollIntervalMs);
    }

    List<Long> getSleepIntervals() {
      return List.copyOf(sleepIntervals);
    }

    @Override
    protected void sleepForTest(long millis) {
      sleepIntervals.add(millis);
    }
  }

  static final class BackoffFakeEngine {

    final WorkflowServiceGrpc.WorkflowServiceImplBase workflowService =
        new WorkflowServiceGrpc.WorkflowServiceImplBase() {
          @Override
          public void triggerWorkflow(
              TriggerWorkflowRequest request, StreamObserver<TriggerWorkflowResponse> resp) {
            resp.onNext(
                TriggerWorkflowResponse.newBuilder().setWorkflowRunId("child-run-backoff").build());
            resp.onCompleted();
          }
        };

    final int notDoneCount;
    private int callCount = 0;

    BackoffFakeEngine(int notDoneCount) {
      this.notDoneCount = notDoneCount;
    }

    final AdminServiceGrpc.AdminServiceImplBase adminService =
        new AdminServiceGrpc.AdminServiceImplBase() {
          @Override
          public void getRunDetails(
              GetRunDetailsRequest request, StreamObserver<GetRunDetailsResponse> resp) {
            callCount++;
            if (callCount <= notDoneCount) {
              resp.onNext(
                  GetRunDetailsResponse.newBuilder()
                      .setStatus(RunStatus.QUEUED)
                      .setDone(false)
                      .build());
            } else {
              resp.onNext(
                  GetRunDetailsResponse.newBuilder()
                      .setStatus(RunStatus.COMPLETED)
                      .setDone(true)
                      .putTaskRuns(
                          "task-1",
                          TaskRunDetail.newBuilder()
                              .setExternalId("task-1")
                              .setStatus(RunStatus.COMPLETED)
                              .setOutput(
                                  com.google.protobuf.ByteString.copyFromUtf8(
                                      "{\"result\":\"ok\"}"))
                              .setReadableId("child-step")
                              .build())
                      .build());
            }
            resp.onCompleted();
          }
        };
  }

  @Workflow(name = "child_workflow", version = "v1")
  static final class ChildWorkflow {

    @Step(actionId = "child:step", order = 1)
    public void step(StepContext ctx) {}
  }

  record ChildInput(String tenantCode) {}

  record ChildOutput(String result) {}

  private GetRunDetailsResponse buildDoneResponse(
      String outputJson, RunStatus status, boolean evicted) {
    GetRunDetailsResponse.Builder builder =
        GetRunDetailsResponse.newBuilder().setStatus(status).setDone(true).setIsEvicted(evicted);
    if (outputJson != null) {
      builder.putTaskRuns(
          "task-1",
          TaskRunDetail.newBuilder()
              .setExternalId("task-1")
              .setStatus(status)
              .setOutput(com.google.protobuf.ByteString.copyFromUtf8(outputJson))
              .setReadableId("child-step")
              .setIsEvicted(evicted)
              .build());
    }
    return builder.build();
  }

  private GetRunDetailsResponse buildFailedResponse(String error, boolean evicted) {
    return GetRunDetailsResponse.newBuilder()
        .setStatus(RunStatus.FAILED)
        .setDone(true)
        .setIsEvicted(evicted)
        .putTaskRuns(
            "task-1",
            TaskRunDetail.newBuilder()
                .setExternalId("task-1")
                .setStatus(RunStatus.FAILED)
                .setError(error)
                .setReadableId("child-step")
                .setIsEvicted(evicted)
                .build())
        .build();
  }

  private GetRunDetailsResponse buildMultiTaskResponse() {
    return GetRunDetailsResponse.newBuilder()
        .setStatus(RunStatus.COMPLETED)
        .setDone(true)
        .putTaskRuns(
            "task-1",
            TaskRunDetail.newBuilder()
                .setExternalId("task-1")
                .setStatus(RunStatus.COMPLETED)
                .setReadableId("step-a")
                .build())
        .putTaskRuns(
            "task-2",
            TaskRunDetail.newBuilder()
                .setExternalId("task-2")
                .setStatus(RunStatus.COMPLETED)
                .setReadableId("step-b")
                .build())
        .build();
  }

  final class FakeEngine {

    final WorkflowServiceImpl workflowService = new WorkflowServiceImpl();
    final AdminServiceImpl adminService = new AdminServiceImpl();

    String capturedTriggerName;
    String capturedTriggerInput;
    String capturedTriggerParentId;
    String capturedTriggerParentTaskRunExternalId;
    String capturedTriggerChildKey;
    String capturedTriggerAdditionalMetadata;
    String nextTriggerRunId = "";

    final List<BulkTriggerWorkflowRequest> capturedBulkRequests = new ArrayList<>();
    List<String> nextBulkRunIds = List.of();

    String capturedGetRunDetailsExternalId;
    GetRunDetailsResponse nextRunDetails =
        GetRunDetailsResponse.newBuilder().setStatus(RunStatus.QUEUED).setDone(false).build();
    java.util.Map<String, GetRunDetailsResponse> nextRunDetailsMap = new java.util.HashMap<>();
  }

  final class WorkflowServiceImpl extends WorkflowServiceImplBase {
    @Override
    public void triggerWorkflow(
        TriggerWorkflowRequest request, StreamObserver<TriggerWorkflowResponse> resp) {
      fakeEngine.capturedTriggerName = request.getName();
      fakeEngine.capturedTriggerInput = request.getInput();
      if (request.hasParentId()) {
        fakeEngine.capturedTriggerParentId = request.getParentId();
      }
      if (request.hasParentTaskRunExternalId()) {
        fakeEngine.capturedTriggerParentTaskRunExternalId = request.getParentTaskRunExternalId();
      }
      if (request.hasChildKey()) {
        fakeEngine.capturedTriggerChildKey = request.getChildKey();
      }
      fakeEngine.capturedTriggerAdditionalMetadata = request.getAdditionalMetadata();
      resp.onNext(
          TriggerWorkflowResponse.newBuilder()
              .setWorkflowRunId(fakeEngine.nextTriggerRunId)
              .build());
      resp.onCompleted();
    }

    @Override
    public void bulkTriggerWorkflow(
        BulkTriggerWorkflowRequest request, StreamObserver<BulkTriggerWorkflowResponse> resp) {
      fakeEngine.capturedBulkRequests.add(request);
      BulkTriggerWorkflowResponse.Builder builder = BulkTriggerWorkflowResponse.newBuilder();
      for (String id : fakeEngine.nextBulkRunIds) {
        builder.addWorkflowRunIds(id);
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
      GetRunDetailsResponse details =
          fakeEngine.nextRunDetailsMap.getOrDefault(
              request.getExternalId(), fakeEngine.nextRunDetails);
      resp.onNext(details);
      resp.onCompleted();
    }
  }

  @Test
  @DisplayName(
      "spawnChild with active span -> additionalMetadata = JSON {\"traceparent\":\"00-...\"}")
  void spawnChild_withActiveSpan_shouldInjectTraceparentJson() {
    fakeEngine.nextTriggerRunId = "child-tp-001";
    fakeEngine.nextRunDetails = buildDoneResponse("{}", RunStatus.COMPLETED, false);
    TraceContextPropagator tcp =
        new TraceContextPropagator(
            TraceparentTestSupport.mockTracerWithCurrent(
                "4bf92f3577b34da6a3ce929d0e0e4736", "00f067aa0ba902b7", true),
            new TraceparentTestSupport.W3CPropagator());
    ChildSpawner spawning = newSpawner(tcp);

    spawning.spawnChild(
        ChildWorkflow.class,
        new ChildInput("t"),
        ChildOutput.class,
        "parent-run-tp-001",
        "parent-task-tp-001",
        0);

    assertThat(fakeEngine.capturedTriggerAdditionalMetadata)
        .isEqualTo("{\"traceparent\":\"00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01\"}");
  }

  @Test
  @DisplayName("spawnChild with no active span -> additionalMetadata is empty string (no-op)")
  void spawnChild_withNoActiveSpan_shouldSetEmptyAdditionalMetadata() {
    fakeEngine.nextTriggerRunId = "child-tp-002";
    fakeEngine.nextRunDetails = buildDoneResponse("{}", RunStatus.COMPLETED, false);
    TraceContextPropagator tcp =
        new TraceContextPropagator(
            TraceparentTestSupport.mockTracerNoSpan(), new TraceparentTestSupport.W3CPropagator());
    ChildSpawner spawning = newSpawner(tcp);

    spawning.spawnChild(
        ChildWorkflow.class,
        new ChildInput("t"),
        ChildOutput.class,
        "parent-run-tp-002",
        "parent-task-tp-002",
        0);

    assertThat(fakeEngine.capturedTriggerAdditionalMetadata).isEmpty();
  }

  private ChildSpawner newSpawner(TraceContextPropagator tcp) {
    return new ChildSpawner(
        WorkflowServiceGrpc.newBlockingV2Stub(
            io.grpc.inprocess.InProcessChannelBuilder.forName(serverName).directExecutor().build()),
        AdminServiceGrpc.newBlockingV2Stub(
            io.grpc.inprocess.InProcessChannelBuilder.forName(serverName).directExecutor().build()),
        mapper,
        10L,
        0L,
        tcp);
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
