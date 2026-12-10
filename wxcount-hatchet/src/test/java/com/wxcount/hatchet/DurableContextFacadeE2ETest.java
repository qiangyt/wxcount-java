/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.v1.dispatcher.V1DispatcherGrpc;
import com.hatchet.v1.dispatcher.V1DispatcherProto;
import com.wxcount.hatchet.sdk.Action;
import com.wxcount.hatchet.sdk.DurableContext;
import com.wxcount.hatchet.sdk.PojoStructMapper;
import com.wxcount.hatchet.sdk.StepContext;
import io.grpc.ManagedChannel;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import io.grpc.testing.GrpcCleanupRule;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Rule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DurableContextFacadeE2ETest {

  @Rule public final GrpcCleanupRule grpcCleanup = new GrpcCleanupRule();

  private FakeV1Dispatcher fakeServer;
  private ManagedChannel grpcChannel;
  private V1DurableWaitChannel sharedChannel;

  @BeforeEach
  void setup() throws Exception {
    fakeServer = new FakeV1Dispatcher();
    String serverName = "hatchet-facade-e2e-" + UUID.randomUUID();
    grpcCleanup.register(
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(fakeServer)
            .build()
            .start());
    grpcChannel =
        grpcCleanup.register(InProcessChannelBuilder.forName(serverName).directExecutor().build());

    V1DispatcherGrpc.V1DispatcherStub stub = V1DispatcherGrpc.newStub(grpcChannel);
    sharedChannel = new V1DurableWaitChannel(stub, "worker-facade");
    sharedChannel.start();
    fakeServer.awaitRegisterWorker();
  }

  @Test
  void sleepFor_throughFacade_shouldCompleteEndToEnd() throws Exception {
    String taskRunId = "task-run-facade-1";
    int invocationCount = 1;

    PojoStructMapper mapper = new PojoStructMapper();
    Action action = new Action("action:durable", "run-1", taskRunId, "{}");
    StepContext stepCtx =
        new StepContext(action, mapper, new java.util.HashMap<>(), new java.util.HashMap<>());
    PerTaskDurableWaitChannel facade =
        new PerTaskDurableWaitChannel(sharedChannel, taskRunId, invocationCount, () -> {});
    DurableContext ctx = new DurableContext(stepCtx, facade, false);

    java.util.concurrent.CompletableFuture<Void> future =
        java.util.concurrent.CompletableFuture.runAsync(() -> ctx.sleepFor(Duration.ofMinutes(5)));

    V1DispatcherProto.DurableTaskWaitForRequest received =
        fakeServer.awaitWaitForRequest(taskRunId, invocationCount, 2, TimeUnit.SECONDS);
    assertThat(received).isNotNull();
    assertThat(received.getWaitForConditions().getSleepConditionsList()).hasSize(1);

    fakeServer.sendWaitForAck(taskRunId, invocationCount, 1L, 1L);
    fakeServer.sendEntryCompleted(taskRunId, invocationCount, 1L, 1L, null);

    future.get(2, TimeUnit.SECONDS);
  }

  @Test
  void waitForEvent_throughFacade_shouldReturnPayload() throws Exception {
    String taskRunId = "task-run-facade-2";
    int invocationCount = 1;
    String eventKey = "user:signup";
    String payloadJson = "{\"userId\":42}";

    PojoStructMapper mapper = new PojoStructMapper();
    Action action = new Action("action:durable", "run-2", taskRunId, "{}");
    StepContext stepCtx =
        new StepContext(action, mapper, new java.util.HashMap<>(), new java.util.HashMap<>());
    PerTaskDurableWaitChannel facade =
        new PerTaskDurableWaitChannel(sharedChannel, taskRunId, invocationCount, () -> {});
    DurableContext ctx = new DurableContext(stepCtx, facade, false);

    java.util.concurrent.CompletableFuture<String> future =
        java.util.concurrent.CompletableFuture.supplyAsync(() -> ctx.waitForEvent(eventKey));

    V1DispatcherProto.DurableTaskWaitForRequest received =
        fakeServer.awaitWaitForRequest(taskRunId, invocationCount, 2, TimeUnit.SECONDS);
    assertThat(received.getWaitForConditions().getUserEventConditionsList()).hasSize(1);
    assertThat(
            received.getWaitForConditions().getUserEventConditionsList().get(0).getUserEventKey())
        .isEqualTo(eventKey);

    fakeServer.sendWaitForAck(taskRunId, invocationCount, 1L, 2L);

    String enginePayload = "{\"CREATE\": {\"" + eventKey + "\": [" + payloadJson + "]}}";
    fakeServer.sendEntryCompleted(
        taskRunId,
        invocationCount,
        1L,
        2L,
        enginePayload.getBytes(java.nio.charset.StandardCharsets.UTF_8));

    String result = future.get(2, TimeUnit.SECONDS);
    assertThat(result).isEqualTo(payloadJson);
  }

  static final class FakeV1Dispatcher extends V1DispatcherGrpc.V1DispatcherImplBase {

    private final AtomicReference<StreamObserver<V1DispatcherProto.DurableTaskResponse>>
        responseObserverRef = new AtomicReference<>();
    private final CountDownLatch registerWorkerLatch = new CountDownLatch(1);
    private final java.util.concurrent.ConcurrentHashMap<
            String, V1DispatcherProto.DurableTaskWaitForRequest>
        waitForRequests = new java.util.concurrent.ConcurrentHashMap<>();

    @Override
    public StreamObserver<V1DispatcherProto.DurableTaskRequest> durableTask(
        StreamObserver<V1DispatcherProto.DurableTaskResponse> responseObserver) {
      responseObserverRef.set(responseObserver);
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
            registerWorkerLatch.countDown();
          } else if (request.hasWaitFor()) {
            V1DispatcherProto.DurableTaskWaitForRequest wf = request.getWaitFor();
            String key = wf.getDurableTaskExternalId() + ":" + wf.getInvocationCount();
            waitForRequests.put(key, wf);
          }
        }

        @Override
        public void onError(Throwable t) {}

        @Override
        public void onCompleted() {}
      };
    }

    void awaitRegisterWorker() throws InterruptedException {
      registerWorkerLatch.await(2, TimeUnit.SECONDS);
    }

    V1DispatcherProto.DurableTaskWaitForRequest awaitWaitForRequest(
        String taskId, int invocationCount, long timeout, TimeUnit unit)
        throws InterruptedException {
      String key = taskId + ":" + invocationCount;
      long deadline = System.currentTimeMillis() + unit.toMillis(timeout);
      while (System.currentTimeMillis() < deadline) {
        V1DispatcherProto.DurableTaskWaitForRequest req = waitForRequests.get(key);
        if (req != null) {
          return req;
        }
        Thread.sleep(10);
      }
      return null;
    }

    void sendWaitForAck(String taskId, int invocationCount, long branchId, long nodeId) {
      StreamObserver<V1DispatcherProto.DurableTaskResponse> obs = responseObserverRef.get();
      if (obs == null) {
        throw new IllegalStateException("response observer not set");
      }
      obs.onNext(
          V1DispatcherProto.DurableTaskResponse.newBuilder()
              .setWaitForAck(
                  V1DispatcherProto.DurableTaskEventWaitForAckResponse.newBuilder()
                      .setRef(
                          V1DispatcherProto.DurableEventLogEntryRef.newBuilder()
                              .setDurableTaskExternalId(taskId)
                              .setInvocationCount(invocationCount)
                              .setBranchId(branchId)
                              .setNodeId(nodeId)
                              .build())
                      .build())
              .build());
    }

    void sendEntryCompleted(
        String taskId, int invocationCount, long branchId, long nodeId, byte[] payload) {
      StreamObserver<V1DispatcherProto.DurableTaskResponse> obs = responseObserverRef.get();
      if (obs == null) {
        throw new IllegalStateException("response observer not set");
      }
      V1DispatcherProto.DurableTaskEventLogEntryCompletedResponse.Builder builder =
          V1DispatcherProto.DurableTaskEventLogEntryCompletedResponse.newBuilder()
              .setRef(
                  V1DispatcherProto.DurableEventLogEntryRef.newBuilder()
                      .setDurableTaskExternalId(taskId)
                      .setInvocationCount(invocationCount)
                      .setBranchId(branchId)
                      .setNodeId(nodeId)
                      .build());
      if (payload != null) {
        builder.setPayload(com.google.protobuf.ByteString.copyFrom(payload));
      }
      obs.onNext(
          V1DispatcherProto.DurableTaskResponse.newBuilder()
              .setEntryCompleted(builder.build())
              .build());
    }
  }
}
