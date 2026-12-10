/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.dispatcher.DispatcherGrpc;
import com.hatchet.dispatcher.DispatcherProto;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.Workflow;
import io.grpc.ManagedChannel;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Rule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

class HatchetWorkerBootstrapDispatcherTest {

  @Rule
  public final io.grpc.testing.GrpcCleanupRule grpcCleanup = new io.grpc.testing.GrpcCleanupRule();

  private FakeDispatcherServer fakeServer;
  private ManagedChannel channel;
  private HatchetWorkerBootstrap bootstrap;

  @BeforeEach
  void setup() throws IOException {
    fakeServer = new FakeDispatcherServer();
    String serverName = "hatchet-dispatcher-test-" + UUID.randomUUID();
    grpcCleanup.register(
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(fakeServer)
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
  @Timeout(value = 10, unit = TimeUnit.SECONDS)
  void listenWithDispatcher_routesActionToBeanStepMethod() throws Exception {
    CountDownLatch invoked = new CountDownLatch(1);
    AtomicReference<String> capturedRunId = new AtomicReference<>();
    GreeterWorkflow bean = new GreeterWorkflow();
    bean.setHandler(
        ctx -> {
          capturedRunId.set(ctx.runId());
          invoked.countDown();
        });

    bootstrap.registerWorkflows(List.of(bean));
    bootstrap.register("test-worker", List.of(GreeterWorkflow.ACTION_ID), List.of());
    bootstrap.listenWithDispatcher();

    fakeServer.awaitListened();
    fakeServer.pushAction(
        GreeterWorkflow.ACTION_ID, "run-xyz", "task-xyz", "{\"tenantCode\":\"t1\"}");

    assertThat(invoked.await(5, TimeUnit.SECONDS)).isTrue();
    bootstrap.stopListen().get(2, TimeUnit.SECONDS);
    assertThat(capturedRunId.get()).isEqualTo("run-xyz");
  }

  @Test
  @Timeout(value = 10, unit = TimeUnit.SECONDS)
  void listenWithDispatcher_unknownAction_shouldThrowAndNotSilentlySwallow() throws Exception {
    bootstrap.registerWorkflows(List.of(new GreeterWorkflow()));
    bootstrap.register("test-worker", List.of(GreeterWorkflow.ACTION_ID), List.of());
    bootstrap.listenWithDispatcher();

    fakeServer.awaitListened();
    fakeServer.pushAction("not-registered", "run-1", "task-1", "{}");

    await()
        .atMost(5, TimeUnit.SECONDS)
        .untilAsserted(
            () ->
                assertThat(fakeServer.failedHandlerMessages)
                    .anyMatch(m -> m.contains("no @Step method registered for actionId")));
    bootstrap.stopListen().get(2, TimeUnit.SECONDS);
  }

  @Test
  void registerWorkflows_shouldExposeActionIdsForRegister() {
    bootstrap.registerWorkflows(List.of(new GreeterWorkflow()));
    bootstrap.register("test-worker", List.of(GreeterWorkflow.ACTION_ID), List.of());

    assertThat(bootstrap.getRegisteredActionIds()).containsExactly(GreeterWorkflow.ACTION_ID);
  }

  @Test
  void registerWorkflows_nullBeanList_shouldThrow() {
    assertThatThrownBy(() -> bootstrap.registerWorkflows(null))
        .isInstanceOf(com.wxcount.hatchet.sdk.HatchetArgumentException.class);
  }

  @Test
  void listenWithDispatcher_withoutRegister_shouldThrow() {
    bootstrap.registerWorkflows(List.of(new GreeterWorkflow()));
    assertThatThrownBy(() -> bootstrap.listenWithDispatcher())
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("must register before");
  }

  @Workflow(name = "greeter-workflow", version = "v1")
  static class GreeterWorkflow {

    public static final String ACTION_ID = "greeter:say-hello";

    private java.util.function.Consumer<StepContext> handler = ctx -> {};

    @Step(actionId = ACTION_ID, order = 1)
    public void handle(StepContext ctx) {
      handler.accept(ctx);
    }

    void setHandler(java.util.function.Consumer<StepContext> handler) {
      this.handler = handler;
    }
  }

  static final class FakeDispatcherServer extends DispatcherGrpc.DispatcherImplBase {

    private final AtomicReference<StreamObserver<DispatcherProto.AssignedAction>> listenLatch =
        new AtomicReference<>();

    private final java.util.concurrent.CountDownLatch listenedLatch =
        new java.util.concurrent.CountDownLatch(1);

    private final java.util.List<String> failedHandlerMessages =
        java.util.Collections.synchronizedList(new java.util.ArrayList<>());

    @Override
    public void register(
        DispatcherProto.WorkerRegisterRequest request,
        StreamObserver<DispatcherProto.WorkerRegisterResponse> responseObserver) {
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

    void pushAction(String actionId, String runId, String taskRunId, String payload) {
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
              .setActionType(DispatcherProto.ActionType.START_STEP_RUN)
              .setTenantId("tenant-test")
              .setJobId("job-1")
              .setJobRunId("job-run-1")
              .setTaskId("task-id-1")
              .build());
    }
  }
}
