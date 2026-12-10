/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.hatchet.dispatcher.DispatcherGrpc;
import com.hatchet.dispatcher.DispatcherProto;
import io.grpc.ManagedChannel;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import io.grpc.testing.GrpcCleanupRule;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import org.junit.Rule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class NoOpWorkflowSampleTest {

  @Rule public final GrpcCleanupRule grpcCleanup = new GrpcCleanupRule();

  private FakeEngine fakeEngine;
  private ManagedChannel channel;
  private HatchetWorkerBootstrap bootstrap;
  private NoOpWorkflowSample sample;

  @BeforeEach
  void setup() throws IOException {
    fakeEngine = new FakeEngine();
    String serverName = "hatchet-test-" + UUID.randomUUID();
    grpcCleanup.register(
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(fakeEngine)
            .build()
            .start());
    channel =
        grpcCleanup.register(InProcessChannelBuilder.forName(serverName).directExecutor().build());
    bootstrap = new HatchetWorkerBootstrap(channel);
    sample = new NoOpWorkflowSample();
    bootstrap.registerWorkflows(List.of(sample));
    bootstrap.register("sample-worker", List.of("sample:no-op"), List.of());
  }

  @AfterEach
  void teardown() {
    if (bootstrap != null) {
      bootstrap.close();
    }
  }

  @Test
  void sample_whenActionPushed_shouldReportStartedThenCompleted() throws Exception {
    bootstrap.listenWithDispatcher();

    fakeEngine.pushAction("sample:no-op", "sample-action-1");

    await()
        .atMost(3, TimeUnit.SECONDS)
        .untilAsserted(
            () ->
                assertThat(fakeEngine.receivedEventTypes)
                    .containsExactly(
                        DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_STARTED,
                        DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_COMPLETED));

    bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);
  }

  static final class FakeEngine extends DispatcherGrpc.DispatcherImplBase {

    final ConcurrentLinkedQueue<DispatcherProto.StepActionEventType> receivedEventTypes =
        new ConcurrentLinkedQueue<>();
    private volatile StreamObserver<DispatcherProto.AssignedAction> listenObserver;

    @Override
    public void register(
        DispatcherProto.WorkerRegisterRequest request,
        StreamObserver<DispatcherProto.WorkerRegisterResponse> responseObserver) {
      responseObserver.onNext(
          DispatcherProto.WorkerRegisterResponse.newBuilder()
              .setWorkerId("worker-sample")
              .setTenantId("tenant-sample")
              .setWorkerName(request.getWorkerName())
              .build());
      responseObserver.onCompleted();
    }

    @Override
    public void listen(
        DispatcherProto.WorkerListenRequest request,
        StreamObserver<DispatcherProto.AssignedAction> responseObserver) {
      this.listenObserver = responseObserver;
    }

    @Override
    public void heartbeat(
        DispatcherProto.HeartbeatRequest request,
        StreamObserver<DispatcherProto.HeartbeatResponse> responseObserver) {
      responseObserver.onNext(DispatcherProto.HeartbeatResponse.newBuilder().build());
      responseObserver.onCompleted();
    }

    @Override
    public void sendStepActionEvent(
        DispatcherProto.StepActionEvent request,
        StreamObserver<DispatcherProto.ActionEventResponse> responseObserver) {
      receivedEventTypes.add(request.getEventType());
      responseObserver.onNext(
          DispatcherProto.ActionEventResponse.newBuilder()
              .setTenantId("tenant-sample")
              .setWorkerId(request.getWorkerId())
              .build());
      responseObserver.onCompleted();
    }

    void pushAction(String actionId, String taskExternalRunId) {
      StreamObserver<DispatcherProto.AssignedAction> obs = listenObserver;
      if (obs == null) {
        throw new IllegalStateException("listen not called");
      }
      obs.onNext(
          DispatcherProto.AssignedAction.newBuilder()
              .setTenantId("tenant-sample")
              .setActionId(actionId)
              .setWorkflowRunId("run-" + taskExternalRunId)
              .setTaskRunExternalId(taskExternalRunId)
              .setActionType(DispatcherProto.ActionType.START_STEP_RUN)
              .build());
    }
  }
}
