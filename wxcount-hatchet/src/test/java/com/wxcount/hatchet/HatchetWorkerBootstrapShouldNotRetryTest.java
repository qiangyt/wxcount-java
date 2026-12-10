/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.dispatcher.DispatcherGrpc;
import com.hatchet.dispatcher.DispatcherProto;
import com.hatchet.v1.dispatcher.V1DispatcherGrpc;
import com.hatchet.v1.dispatcher.V1DispatcherProto;
import com.wxcount.common.document.easydoc.EasyDocPermanentException;
import com.wxcount.hatchet.sdk.DurableContext;
import com.wxcount.hatchet.sdk.DurableTask;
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
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Rule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class HatchetWorkerBootstrapShouldNotRetryTest {

  @Rule public final GrpcCleanupRule grpcCleanup = new GrpcCleanupRule();

  private FakeShouldNotRetryDispatcher fakeServer;
  private ManagedChannel channel;
  private HatchetWorkerBootstrap bootstrap;

  @BeforeEach
  void setup() throws IOException {
    fakeServer = new FakeShouldNotRetryDispatcher();
    String serverName = "hatchet-shouldnotretry-test-" + UUID.randomUUID();
    grpcCleanup.register(
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(fakeServer)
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
  @Timeout(value = 10, unit = TimeUnit.SECONDS)
  void stepAction_whenStepThrowsPermanent_shouldReportShouldNotRetryTrue() throws Exception {
    ThrowingStepWorkflow bean = new ThrowingStepWorkflow();
    bean.setFailure(new EasyDocPermanentException("easydoc 401 api-key invalid"));

    bootstrap.registerWorkflow(bean);
    bootstrap.register("test-worker", List.of(ThrowingStepWorkflow.ACTION_ID), List.of());
    bootstrap.listenWithDispatcher();

    fakeServer.awaitListened();
    fakeServer.pushAction(ThrowingStepWorkflow.ACTION_ID, "run-1", "task-1", "{}");

    await()
        .atMost(5, TimeUnit.SECONDS)
        .untilAsserted(() -> assertThat(fakeServer.lastFailedEvent.get()).isNotNull());
    bootstrap.stopListen().get(2, TimeUnit.SECONDS);

    DispatcherProto.StepActionEvent failed = fakeServer.lastFailedEvent.get();
    assertThat(failed.getShouldNotRetry()).isTrue();
  }

  @Test
  @Timeout(value = 10, unit = TimeUnit.SECONDS)
  void stepAction_whenStepThrowsTransient_shouldReportShouldNotRetryFalse() throws Exception {
    ThrowingStepWorkflow bean = new ThrowingStepWorkflow();
    bean.setFailure(new IllegalStateException("transient, retryable"));

    bootstrap.registerWorkflow(bean);
    bootstrap.register("test-worker", List.of(ThrowingStepWorkflow.ACTION_ID), List.of());
    bootstrap.listenWithDispatcher();

    fakeServer.awaitListened();
    fakeServer.pushAction(ThrowingStepWorkflow.ACTION_ID, "run-1", "task-1", "{}");

    await()
        .atMost(5, TimeUnit.SECONDS)
        .untilAsserted(() -> assertThat(fakeServer.lastFailedEvent.get()).isNotNull());
    bootstrap.stopListen().get(2, TimeUnit.SECONDS);

    DispatcherProto.StepActionEvent failed = fakeServer.lastFailedEvent.get();
    assertThat(failed.getShouldNotRetry()).isFalse();
  }

  @Test
  @Timeout(value = 10, unit = TimeUnit.SECONDS)
  void durableAction_whenTaskThrowsWrappedPermanent_shouldReportShouldNotRetryTrue()
      throws Exception {
    ThrowingDurableWorkflow bean = new ThrowingDurableWorkflow();
    bean.setFailure(
        new RuntimeException("outer wrapper", new EasyDocPermanentException("file corrupted")));

    bootstrap.registerWorkflow(bean);
    bootstrap.register(
        "test-worker", List.of(ThrowingDurableWorkflow.DURABLE_ACTION_ID), List.of());
    bootstrap.listenWithDispatcher();

    fakeServer.awaitListened();
    fakeServer.pushAction(ThrowingDurableWorkflow.DURABLE_ACTION_ID, "run-1", "task-1", "{}");

    await()
        .atMost(5, TimeUnit.SECONDS)
        .untilAsserted(() -> assertThat(fakeServer.lastFailedEvent.get()).isNotNull());
    bootstrap.stopListen().get(2, TimeUnit.SECONDS);

    DispatcherProto.StepActionEvent failed = fakeServer.lastFailedEvent.get();
    assertThat(failed.getShouldNotRetry()).isTrue();
  }

  @Test
  @Timeout(value = 10, unit = TimeUnit.SECONDS)
  void durableAction_whenTaskThrowsTransient_shouldReportShouldNotRetryFalse() throws Exception {
    ThrowingDurableWorkflow bean = new ThrowingDurableWorkflow();
    bean.setFailure(new RuntimeException("easydoc 429 rate limited"));

    bootstrap.registerWorkflow(bean);
    bootstrap.register(
        "test-worker", List.of(ThrowingDurableWorkflow.DURABLE_ACTION_ID), List.of());
    bootstrap.listenWithDispatcher();

    fakeServer.awaitListened();
    fakeServer.pushAction(ThrowingDurableWorkflow.DURABLE_ACTION_ID, "run-1", "task-1", "{}");

    await()
        .atMost(5, TimeUnit.SECONDS)
        .untilAsserted(() -> assertThat(fakeServer.lastFailedEvent.get()).isNotNull());
    bootstrap.stopListen().get(2, TimeUnit.SECONDS);

    DispatcherProto.StepActionEvent failed = fakeServer.lastFailedEvent.get();
    assertThat(failed.getShouldNotRetry()).isFalse();
  }

  @Test
  void isPermanentFailure_directPermanent_returnsTrue() {
    assertThat(HatchetWorkerBootstrap.isPermanentFailure(new EasyDocPermanentException("401")))
        .isTrue();
  }

  @Test
  void isPermanentFailure_wrappedOnce_returnsTrue() {
    RuntimeException wrapped =
        new RuntimeException("layer-1", new EasyDocPermanentException("400 unsupported format"));
    assertThat(HatchetWorkerBootstrap.isPermanentFailure(wrapped)).isTrue();
  }

  @Test
  void isPermanentFailure_wrappedTwice_returnsTrue() {
    RuntimeException wrapped =
        new RuntimeException(
            "layer-1",
            new IllegalStateException("layer-2", new EasyDocPermanentException("corrupted")));
    assertThat(HatchetWorkerBootstrap.isPermanentFailure(wrapped)).isTrue();
  }

  @Test
  void isPermanentFailure_plainRuntimeException_returnsFalse() {
    RuntimeException plain =
        new RuntimeException("transient", new IllegalArgumentException("argument"));
    assertThat(HatchetWorkerBootstrap.isPermanentFailure(plain)).isFalse();
  }

  @Test
  void isPermanentFailure_noCause_returnsFalse() {
    assertThat(HatchetWorkerBootstrap.isPermanentFailure(new RuntimeException("no cause")))
        .isFalse();
  }

  @Workflow(name = "throwing-step-workflow", version = "v1")
  static class ThrowingStepWorkflow {

    static final String ACTION_ID = "throwing:step";

    private RuntimeException failure = new RuntimeException("unset");

    @Step(actionId = ACTION_ID, order = 1)
    public void handle(StepContext ctx) {
      throw failure;
    }

    void setFailure(RuntimeException failure) {
      this.failure = failure;
    }
  }

  @Workflow(name = "throwing-durable-workflow", version = "v1")
  static class ThrowingDurableWorkflow {

    static final String DURABLE_ACTION_ID = "throwing:durable";

    private RuntimeException failure = new RuntimeException("unset");

    @DurableTask(actionId = DURABLE_ACTION_ID)
    public String handle(DurableContext ctx) {
      throw failure;
    }

    void setFailure(RuntimeException failure) {
      this.failure = failure;
    }
  }

  static final class FakeShouldNotRetryDispatcher extends DispatcherGrpc.DispatcherImplBase
      implements V1DispatcherGrpc.AsyncService {

    private final AtomicReference<StreamObserver<DispatcherProto.AssignedAction>> listenLatch =
        new AtomicReference<>();

    private final CountDownLatch listenedLatch = new CountDownLatch(1);

    private final AtomicReference<DispatcherProto.StepActionEvent> lastFailedEvent =
        new AtomicReference<>();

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
        lastFailedEvent.set(request);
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
        public void onError(Throwable t) {

        }

        @Override
        public void onCompleted() {

        }
      };
    }
  }
}
