/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.dispatcher.DispatcherGrpc;
import com.hatchet.dispatcher.DispatcherProto;
import com.hatchet.v1.dispatcher.V1DispatcherGrpc;
import com.hatchet.v1.dispatcher.V1DispatcherProto;
import com.hatchet.v1.workflows.AdminServiceGrpc;
import com.hatchet.v1.workflows.V1WorkflowsProto;
import com.hatchet.workflows.WorkflowServiceGrpc;
import com.wxcount.hatchet.sdk.DurableContext;
import com.wxcount.hatchet.sdk.DurableTask;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.Workflow;
import io.grpc.ManagedChannel;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import io.grpc.testing.GrpcCleanupRule;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Rule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HatchetWorkerBootstrapDualAnnotationTest {

  @Rule public final GrpcCleanupRule grpcCleanup = new GrpcCleanupRule();

  private FakeDualDispatcher fakeServer;
  private ManagedChannel channel;
  private HatchetWorkerBootstrap bootstrap;

  @BeforeEach
  void setup() throws IOException {
    fakeServer = new FakeDualDispatcher();
    String serverName = "hatchet-dual-test-" + UUID.randomUUID();
    grpcCleanup.register(
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(fakeServer)
            .addService(WorkflowServiceGrpc.bindService(fakeServer))
            .addService(AdminServiceGrpc.bindService(fakeServer))
            .addService(V1DispatcherGrpc.bindService(fakeServer))
            .build()
            .start());
    channel =
        grpcCleanup.register(InProcessChannelBuilder.forName(serverName).directExecutor().build());
    bootstrap = new HatchetWorkerBootstrap(channel);
  }

  @AfterEach
  void teardown() {
    if (bootstrap != null) {
      bootstrap.close();
    }
  }

  @Test
  void registerWorkflow_pureDurableTaskBean_durableIndexHasActionId_stepIndexDoesNot() {
    PureDurableWorkflow bean = new PureDurableWorkflow();
    bootstrap.registerWorkflow(bean);
    bootstrap.register("test-worker", List.of(), List.of());

    assertThat(bootstrap.getRegisteredDurableActionIds())
        .containsExactly(PureDurableWorkflow.DURABLE_ACTION_ID);
    assertThat(bootstrap.getRegisteredActionIds())
        .containsExactly(PureDurableWorkflow.DURABLE_ACTION_ID);
  }

  @Test
  void registerWorkflow_dualAnnotationBean_bothIndexesContainRespectiveActionIds() {
    DualAnnotationWorkflow bean = new DualAnnotationWorkflow();
    bootstrap.registerWorkflow(bean);
    bootstrap.register("test-worker", List.of(), List.of());

    assertThat(bootstrap.getRegisteredActionIds())
        .containsExactlyInAnyOrder(
            DualAnnotationWorkflow.STEP_ACTION_ID, DualAnnotationWorkflow.DURABLE_ACTION_ID);
    assertThat(bootstrap.getRegisteredDurableActionIds())
        .containsExactly(DualAnnotationWorkflow.DURABLE_ACTION_ID);
  }

  @Test
  void getRegisteredActionIds_returnsUnionOfBothDispatchers() {
    bootstrap.registerWorkflow(new PureStepWorkflow());
    bootstrap.registerWorkflow(new PureDurableWorkflow());
    bootstrap.register("test-worker", List.of(), List.of());

    assertThat(bootstrap.getRegisteredActionIds())
        .containsExactlyInAnyOrder(
            PureStepWorkflow.STEP_ACTION_ID, PureDurableWorkflow.DURABLE_ACTION_ID);
  }

  @Test
  void register_withEmptyActions_collectsBothDispatcherActionIds() {
    bootstrap.registerWorkflow(new PureStepWorkflow());
    bootstrap.registerWorkflow(new PureDurableWorkflow());
    bootstrap.register("test-worker", List.of(), List.of());

    DispatcherProto.WorkerRegisterRequest captured = fakeServer.lastRegisterRequest.get();
    assertThat(captured).isNotNull();
    assertThat(captured.getActionsList())
        .containsExactlyInAnyOrder(
            PureStepWorkflow.STEP_ACTION_ID, PureDurableWorkflow.DURABLE_ACTION_ID);
  }

  @Test
  void registerWorkflow_crossDispatcherDuplicateActionId_shouldThrowStateException() {

    bootstrap.registerWorkflow(new ConflictStepWorkflow());
    bootstrap.registerWorkflow(new ConflictDurableWorkflow());

    assertThatThrownBy(() -> bootstrap.register("test-worker", List.of(), List.of()))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("conflict:action")
        .hasMessageContaining("both @Step and @DurableTask");
  }

  @Test
  @Timeout(value = 10, unit = TimeUnit.SECONDS)
  void listenWithDispatcher_durableAction_invokesDurableTaskMethod() throws Exception {
    CountDownLatch invoked = new CountDownLatch(1);
    AtomicBoolean capturedReplaying = new AtomicBoolean();
    PureDurableWorkflow bean = new PureDurableWorkflow();
    bean.setHandler(
        ctx -> {
          capturedReplaying.set(ctx.isReplaying());
          invoked.countDown();
        });

    bootstrap.registerWorkflow(bean);
    bootstrap.register("test-worker", List.of(PureDurableWorkflow.DURABLE_ACTION_ID), List.of());
    bootstrap.listenWithDispatcher();

    fakeServer.awaitListened();
    fakeServer.pushAction(PureDurableWorkflow.DURABLE_ACTION_ID, "run-xyz", "task-xyz", "{}");

    assertThat(invoked.await(5, TimeUnit.SECONDS)).isTrue();
    bootstrap.stopListen().get(2, TimeUnit.SECONDS);
    assertThat(capturedReplaying.get()).isFalse();
  }

  @Test
  @Timeout(value = 10, unit = TimeUnit.SECONDS)
  void listenWithDispatcher_durableActionSameTaskRunExternalIdAgain_isReplayingTrue()
      throws Exception {
    CountDownLatch firstInvoked = new CountDownLatch(1);
    CountDownLatch secondInvoked = new CountDownLatch(1);
    AtomicBoolean firstReplaying = new AtomicBoolean();
    AtomicBoolean secondReplaying = new AtomicBoolean();
    PureDurableWorkflow bean = new PureDurableWorkflow();
    bean.setHandler(
        ctx -> {
          if (firstInvoked.getCount() > 0) {
            firstReplaying.set(ctx.isReplaying());
            firstInvoked.countDown();
          } else {
            secondReplaying.set(ctx.isReplaying());
            secondInvoked.countDown();
          }
        });

    bootstrap.registerWorkflow(bean);
    bootstrap.register("test-worker", List.of(PureDurableWorkflow.DURABLE_ACTION_ID), List.of());
    bootstrap.listenWithDispatcher();

    fakeServer.awaitListened();
    String taskRunExternalId = "task-xyz-001";
    fakeServer.pushAction(
        PureDurableWorkflow.DURABLE_ACTION_ID, "run-xyz", taskRunExternalId, "{}");
    assertThat(firstInvoked.await(5, TimeUnit.SECONDS)).isTrue();
    assertThat(firstReplaying.get()).isFalse();

    fakeServer.pushAction(
        PureDurableWorkflow.DURABLE_ACTION_ID, "run-xyz", taskRunExternalId, "{}", 2);
    assertThat(secondInvoked.await(5, TimeUnit.SECONDS)).isTrue();
    bootstrap.stopListen().get(2, TimeUnit.SECONDS);
    assertThat(secondReplaying.get()).isTrue();
  }

  @Test
  @Timeout(value = 10, unit = TimeUnit.SECONDS)
  void listenWithDispatcher_durableAction_spawnChildWorks() throws Exception {
    CountDownLatch invoked = new CountDownLatch(1);
    AtomicReference<String> capturedChildOutput = new AtomicReference<>();
    PureDurableWorkflow bean = new PureDurableWorkflow();
    bean.setHandler(
        ctx -> {
          String output =
              ctx.spawnChild(ChildWorkflow.class, new ChildInput("hello"), String.class);
          capturedChildOutput.set(output);
          invoked.countDown();
        });

    bootstrap.registerWorkflow(bean);
    bootstrap.register("test-worker", List.of(PureDurableWorkflow.DURABLE_ACTION_ID), List.of());
    bootstrap.listenWithDispatcher();

    fakeServer.awaitListened();
    fakeServer.pushAction(PureDurableWorkflow.DURABLE_ACTION_ID, "run-xyz", "task-xyz", "{}");

    assertThat(invoked.await(5, TimeUnit.SECONDS)).isTrue();
    bootstrap.stopListen().get(2, TimeUnit.SECONDS);
    assertThat(capturedChildOutput.get()).isEqualTo("child-done");
  }

  @Test
  void registerWorkflow_afterDispatcherInitialized_shouldThrowStateException() {
    bootstrap.registerWorkflow(new PureStepWorkflow());
    bootstrap.register("test-worker", List.of(), List.of());

    bootstrap.getRegisteredActionIds();

    assertThatThrownBy(() -> bootstrap.registerWorkflow(new PureDurableWorkflow()))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("cannot registerWorkflow after dispatcher initialized");
  }

  @Test
  void registerWorkflows_afterDispatcherInitialized_shouldThrowStateException() {
    bootstrap.registerWorkflow(new PureStepWorkflow());
    bootstrap.register("test-worker", List.of(), List.of());
    bootstrap.getRegisteredActionIds();

    assertThatThrownBy(() -> bootstrap.registerWorkflows(List.of(new PureDurableWorkflow())))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("cannot registerWorkflows after dispatcher initialized");
  }

  @Test
  void registerWorkflow_pureStepBean_stepIndexHasActionId_durableIndexDoesNot() {
    PureStepWorkflow bean = new PureStepWorkflow();
    bootstrap.registerWorkflow(bean);
    bootstrap.register("test-worker", List.of(), List.of());

    assertThat(bootstrap.getRegisteredActionIds()).containsExactly(PureStepWorkflow.STEP_ACTION_ID);
    assertThat(bootstrap.getRegisteredDurableActionIds()).isEmpty();
  }

  @Workflow(name = "pure-step", version = "v1")
  static class PureStepWorkflow {
    static final String STEP_ACTION_ID = "pure-step:handle";

    @Step(actionId = STEP_ACTION_ID, order = 1)
    public void handle(StepContext ctx) {}
  }

  @Workflow(name = "pure-durable", version = "v1")
  static class PureDurableWorkflow {
    static final String DURABLE_ACTION_ID = "pure-durable:handle";

    private java.util.function.Consumer<DurableContext> handler = ctx -> {};

    @DurableTask(actionId = DURABLE_ACTION_ID)
    public String handle(DurableContext ctx) {
      handler.accept(ctx);
      return "done";
    }

    void setHandler(java.util.function.Consumer<DurableContext> handler) {
      this.handler = handler;
    }
  }

  @Workflow(name = "dual-annotation", version = "v1")
  static class DualAnnotationWorkflow {
    static final String STEP_ACTION_ID = "dual:step";
    static final String DURABLE_ACTION_ID = "dual:durable";

    @Step(actionId = STEP_ACTION_ID, order = 1)
    public void handleStep(StepContext ctx) {}

    @DurableTask(actionId = DURABLE_ACTION_ID)
    public String handleDurable(DurableContext ctx) {
      return "done";
    }
  }

  @Workflow(name = "conflict-step", version = "v1")
  static class ConflictStepWorkflow {
    static final String CONFLICT_ACTION_ID = "conflict:action";

    @Step(actionId = CONFLICT_ACTION_ID, order = 1)
    public void handle(StepContext ctx) {}
  }

  @Workflow(name = "conflict-durable", version = "v1")
  static class ConflictDurableWorkflow {
    static final String CONFLICT_ACTION_ID = "conflict:action";

    @DurableTask(actionId = CONFLICT_ACTION_ID)
    public String handle(DurableContext ctx) {
      return "done";
    }
  }

  @Workflow(name = "child-workflow", version = "v1")
  static class ChildWorkflow {
    @Step(actionId = "child:step", order = 1)
    public void handle(StepContext ctx) {}
  }

  static record ChildInput(String value) {}

  static final class FakeDualDispatcher extends DispatcherGrpc.DispatcherImplBase
      implements WorkflowServiceGrpc.AsyncService,
          AdminServiceGrpc.AsyncService,
          V1DispatcherGrpc.AsyncService {

    final AtomicReference<DispatcherProto.WorkerRegisterRequest> lastRegisterRequest =
        new AtomicReference<>();
    private final AtomicReference<StreamObserver<DispatcherProto.AssignedAction>> listenLatch =
        new AtomicReference<>();
    private final CountDownLatch listenedLatch = new CountDownLatch(1);
    private final java.util.List<String> failedHandlerMessages =
        java.util.Collections.synchronizedList(new java.util.ArrayList<>());

    @Override
    public void register(
        DispatcherProto.WorkerRegisterRequest request,
        StreamObserver<DispatcherProto.WorkerRegisterResponse> responseObserver) {
      lastRegisterRequest.set(request);
      responseObserver.onNext(
          DispatcherProto.WorkerRegisterResponse.newBuilder()
              .setWorkerId("worker-test")
              .setTenantId("tenant-test")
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

    void pushAction(String actionId, String runId, String taskRunId, String payload) {
      pushAction(actionId, runId, taskRunId, payload, 0);
    }

    void pushAction(
        String actionId,
        String runId,
        String taskRunId,
        String payload,
        int durableInvocationCount) {
      StreamObserver<DispatcherProto.AssignedAction> obs = listenLatch.get();
      if (obs == null) {
        throw new IllegalStateException("listen not yet called by client");
      }
      DispatcherProto.AssignedAction.Builder builder =
          DispatcherProto.AssignedAction.newBuilder()
              .setActionId(actionId)
              .setWorkflowRunId(runId)
              .setTaskRunExternalId(taskRunId)
              .setActionPayload(payload)
              .setActionType(DispatcherProto.ActionType.START_STEP_RUN)
              .setTenantId("tenant-test")
              .setJobId("job-1")
              .setJobRunId("job-run-1")
              .setTaskId("task-id-1");
      if (durableInvocationCount > 0) {
        builder.setDurableTaskInvocationCount(durableInvocationCount);
      }
      obs.onNext(builder.build());
    }

    @Override
    public void sendStepActionEvent(
        DispatcherProto.StepActionEvent request,
        StreamObserver<DispatcherProto.ActionEventResponse> responseObserver) {
      if (request.getEventType() == DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_FAILED) {
        failedHandlerMessages.add(request.getEventPayload());
      }
      responseObserver.onNext(DispatcherProto.ActionEventResponse.newBuilder().build());
      responseObserver.onCompleted();
    }

    @Override
    public void triggerWorkflow(
        com.hatchet.v1.shared.trigger.TriggerProto.TriggerWorkflowRequest request,
        StreamObserver<com.hatchet.workflows.WorkflowsProto.TriggerWorkflowResponse>
            responseObserver) {
      responseObserver.onNext(
          com.hatchet.workflows.WorkflowsProto.TriggerWorkflowResponse.newBuilder()
              .setWorkflowRunId("child-run-001")
              .build());
      responseObserver.onCompleted();
    }

    @Override
    public void getRunDetails(
        V1WorkflowsProto.GetRunDetailsRequest request,
        StreamObserver<V1WorkflowsProto.GetRunDetailsResponse> responseObserver) {
      V1WorkflowsProto.TaskRunDetail taskRun =
          V1WorkflowsProto.TaskRunDetail.newBuilder()
              .setExternalId("task-child-001")
              .setStatus(V1WorkflowsProto.RunStatus.COMPLETED)
              .setOutput(com.google.protobuf.ByteString.copyFromUtf8("\"child-done\""))
              .build();
      responseObserver.onNext(
          V1WorkflowsProto.GetRunDetailsResponse.newBuilder()
              .setDone(true)
              .setStatus(V1WorkflowsProto.RunStatus.COMPLETED)
              .putTaskRuns("task-child-001", taskRun)
              .build());
      responseObserver.onCompleted();
    }

    @Override
    public StreamObserver<V1DispatcherProto.DurableTaskRequest> durableTask(
        StreamObserver<V1DispatcherProto.DurableTaskResponse> responseObserver) {
      return new StreamObserver<>() {
        @Override
        public void onNext(V1DispatcherProto.DurableTaskRequest request) {
          if (request.hasRegisterWorker()) {
            responseObserver.onNext(
                V1DispatcherProto.DurableTaskResponse.newBuilder()
                    .setRegisterWorker(
                        V1DispatcherProto.DurableTaskResponseRegisterWorker.newBuilder()
                            .setWorkerId(request.getRegisterWorker().getWorkerId())
                            .build())
                    .build());
          }
        }

        @Override
        public void onError(Throwable t) {}

        @Override
        public void onCompleted() {}
      };
    }
  }
}
