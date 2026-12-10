/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.v1.dispatcher.V1DispatcherGrpc;
import com.hatchet.v1.dispatcher.V1DispatcherProto;
import com.wxcount.hatchet.sdk.WaitCondition;
import com.wxcount.hatchet.sdk.WaitResult;
import io.grpc.ManagedChannel;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import io.grpc.testing.GrpcCleanupRule;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Rule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class V1DurableWaitChannelTest {

  @Rule public final GrpcCleanupRule grpcCleanup = new GrpcCleanupRule();

  private FakeV1Dispatcher fakeServer;
  private ManagedChannel channel;
  private V1DurableWaitChannel waitChannel;

  @BeforeEach
  void setup() throws Exception {
    fakeServer = new FakeV1Dispatcher();
    String serverName = "hatchet-v1-test-" + UUID.randomUUID();
    grpcCleanup.register(
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(fakeServer)
            .build()
            .start());
    channel =
        grpcCleanup.register(InProcessChannelBuilder.forName(serverName).directExecutor().build());

    V1DispatcherGrpc.V1DispatcherStub stub = V1DispatcherGrpc.newStub(channel);
    waitChannel = new V1DurableWaitChannel(stub, "worker-test");
    waitChannel.start();
    fakeServer.awaitRegisterWorker();
  }

  @AfterEach
  void teardown() {
    if (waitChannel != null) {
      waitChannel.stop();
    }
  }

  @Test
  void waitFor_sleepCondition_shouldReturnSleepResult() throws Exception {
    String taskId = "task-sleep-1";
    int invocationCount = 1;
    Duration fiveMinutes = Duration.ofMinutes(5);

    CompletableFuture<WaitResult> future =
        CompletableFuture.supplyAsync(
            () ->
                waitChannel.waitFor(
                    taskId, invocationCount, List.of(WaitCondition.sleepFor(fiveMinutes))));

    V1DispatcherProto.DurableTaskWaitForRequest received =
        fakeServer.awaitWaitForRequest(taskId, invocationCount, 2, TimeUnit.SECONDS);
    assertThat(received).isNotNull();
    assertThat(received.getWaitForConditions().getSleepConditionsList()).hasSize(1);

    String sleepFor = received.getWaitForConditions().getSleepConditionsList().get(0).getSleepFor();
    assertThat(sleepFor).isEqualTo("300s");

    String orGroupId =
        received.getWaitForConditions().getSleepConditionsList().get(0).getBase().getOrGroupId();
    assertThat(orGroupId).isNotBlank();
    assertThat(java.util.UUID.fromString(orGroupId)).isNotNull();
    assertThat(
            received.getWaitForConditions().getSleepConditionsList().get(0).getBase().getAction())
        .isEqualTo(com.hatchet.v1.shared.condition.ConditionProto.Action.QUEUE);

    fakeServer.sendWaitForAck(taskId, invocationCount, 1L, 1L);
    fakeServer.sendEntryCompleted(taskId, invocationCount, 1L, 1L, null);

    WaitResult result = future.get(2, TimeUnit.SECONDS);
    assertThat(result.type()).isEqualTo(WaitResult.Type.SLEEP);
  }

  @Test
  void waitFor_eventCondition_shouldReturnEventResultWithPayload() throws Exception {
    String taskId = "task-event-1";
    int invocationCount = 1;
    String eventKey = "user:update";
    String payloadJson = "{\"status\":\"ok\"}";

    CompletableFuture<WaitResult> future =
        CompletableFuture.supplyAsync(
            () ->
                waitChannel.waitFor(
                    taskId, invocationCount, List.of(WaitCondition.event(eventKey))));

    V1DispatcherProto.DurableTaskWaitForRequest received =
        fakeServer.awaitWaitForRequest(taskId, invocationCount, 2, TimeUnit.SECONDS);
    assertThat(received.getWaitForConditions().getUserEventConditionsList()).hasSize(1);
    assertThat(
            received.getWaitForConditions().getUserEventConditionsList().get(0).getUserEventKey())
        .isEqualTo(eventKey);

    fakeServer.sendWaitForAck(taskId, invocationCount, 1L, 2L);

    String enginePayload = "{\"CREATE\": {\"" + eventKey + "\": [" + payloadJson + "]}}";
    fakeServer.sendEntryCompleted(
        taskId,
        invocationCount,
        1L,
        2L,
        enginePayload.getBytes(java.nio.charset.StandardCharsets.UTF_8));

    WaitResult result = future.get(2, TimeUnit.SECONDS);
    assertThat(result.type()).isEqualTo(WaitResult.Type.EVENT);
    assertThat(result.eventKey()).isEqualTo(eventKey);

    assertThat(result.payload()).isEqualTo(payloadJson);
  }

  @Test
  void waitFor_orGroup_shouldReturnFirstTriggeredCondition() throws Exception {
    String taskId = "task-or-1";
    int invocationCount = 1;
    String eventKey = "user:timeout";

    CompletableFuture<WaitResult> future =
        CompletableFuture.supplyAsync(
            () ->
                waitChannel.waitFor(
                    taskId,
                    invocationCount,
                    List.of(
                        WaitCondition.sleepFor(Duration.ofMinutes(10)),
                        WaitCondition.event(eventKey))));

    V1DispatcherProto.DurableTaskWaitForRequest received =
        fakeServer.awaitWaitForRequest(taskId, invocationCount, 2, TimeUnit.SECONDS);
    assertThat(received.getWaitForConditions().getSleepConditionsList()).hasSize(1);
    assertThat(received.getWaitForConditions().getUserEventConditionsList()).hasSize(1);

    String sleepOrGroupId =
        received.getWaitForConditions().getSleepConditionsList().get(0).getBase().getOrGroupId();
    String eventOrGroupId =
        received
            .getWaitForConditions()
            .getUserEventConditionsList()
            .get(0)
            .getBase()
            .getOrGroupId();
    assertThat(eventOrGroupId).isEqualTo(sleepOrGroupId);
    assertThat(
            received
                .getWaitForConditions()
                .getUserEventConditionsList()
                .get(0)
                .getBase()
                .getReadableDataKey())
        .isEqualTo(eventKey);

    fakeServer.sendWaitForAck(taskId, invocationCount, 1L, 3L);

    fakeServer.sendEntryCompleted(
        taskId,
        invocationCount,
        1L,
        3L,
        ("{\"CREATE\": {\"" + eventKey + "\": [{\"triggered\":\"event\"}]}}")
            .getBytes(java.nio.charset.StandardCharsets.UTF_8));

    WaitResult result = future.get(2, TimeUnit.SECONDS);
    assertThat(result.type()).isEqualTo(WaitResult.Type.EVENT);
    assertThat(result.eventKey()).isEqualTo(eventKey);
  }

  @Test
  void waitFor_errorResponse_shouldThrowHatchetStateException() throws Exception {
    String taskId = "task-error-1";
    int invocationCount = 1;

    CompletableFuture<WaitResult> future =
        CompletableFuture.supplyAsync(
            () ->
                waitChannel.waitFor(
                    taskId,
                    invocationCount,
                    List.of(WaitCondition.sleepFor(Duration.ofMinutes(1)))));

    fakeServer.awaitWaitForRequest(taskId, invocationCount, 2, TimeUnit.SECONDS);
    fakeServer.sendError(taskId, invocationCount, "engine internal error");

    assertThatThrownBy(() -> future.get(2, TimeUnit.SECONDS))
        .hasCauseInstanceOf(com.wxcount.hatchet.sdk.HatchetStateException.class)
        .hasMessageContaining("engine internal error");
  }

  @Test
  void waitFor_errorNullRef_shouldFailAllPending() throws Exception {
    String taskId = "task-error-null";
    int invocationCount = 1;

    CompletableFuture<WaitResult> future =
        CompletableFuture.supplyAsync(
            () ->
                waitChannel.waitFor(
                    taskId,
                    invocationCount,
                    List.of(WaitCondition.sleepFor(Duration.ofMinutes(1)))));

    fakeServer.awaitWaitForRequest(taskId, invocationCount, 2, TimeUnit.SECONDS);

    fakeServer.sendError(taskId, invocationCount, "stream level error", false);

    assertThatThrownBy(() -> future.get(2, TimeUnit.SECONDS))
        .hasCauseInstanceOf(com.wxcount.hatchet.sdk.HatchetStateException.class)
        .hasMessageContaining("stream level error");
  }

  @Test
  void waitFor_serverEvict_shouldThrowHatchetRunEvictedException() throws Exception {
    String taskId = "task-evict-1";
    int invocationCount = 1;

    CompletableFuture<WaitResult> future =
        CompletableFuture.supplyAsync(
            () ->
                waitChannel.waitFor(
                    taskId,
                    invocationCount,
                    List.of(WaitCondition.sleepFor(Duration.ofMinutes(1)))));

    fakeServer.awaitWaitForRequest(taskId, invocationCount, 2, TimeUnit.SECONDS);
    fakeServer.sendServerEvict(taskId, invocationCount, "stale invocation");

    assertThatThrownBy(() -> future.get(2, TimeUnit.SECONDS))
        .hasCauseInstanceOf(com.wxcount.hatchet.sdk.HatchetRunEvictedException.class)
        .hasMessageContaining("stale invocation");
  }

  @Test
  void waitFor_twoConcurrentTasks_shouldNotCrosstalk() throws Exception {
    String taskA = "task-a";
    String taskB = "task-b";
    int invA = 1;
    int invB = 1;

    CompletableFuture<WaitResult> futureA =
        CompletableFuture.supplyAsync(
            () -> waitChannel.waitFor(taskA, invA, List.of(WaitCondition.event("event:a"))));
    CompletableFuture<WaitResult> futureB =
        CompletableFuture.supplyAsync(
            () -> waitChannel.waitFor(taskB, invB, List.of(WaitCondition.event("event:b"))));

    fakeServer.awaitWaitForRequest(taskA, invA, 2, TimeUnit.SECONDS);
    fakeServer.awaitWaitForRequest(taskB, invB, 2, TimeUnit.SECONDS);

    fakeServer.sendWaitForAck(taskA, invA, 1L, 10L);
    fakeServer.sendWaitForAck(taskB, invB, 2L, 20L);

    fakeServer.sendEntryCompleted(
        taskB,
        invB,
        2L,
        20L,
        "{\"CREATE\": {\"event:b\": [{\"from\":\"b\"}]}}"
            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    fakeServer.sendEntryCompleted(
        taskA,
        invA,
        1L,
        10L,
        "{\"CREATE\": {\"event:a\": [{\"from\":\"a\"}]}}"
            .getBytes(java.nio.charset.StandardCharsets.UTF_8));

    WaitResult resultB = futureB.get(2, TimeUnit.SECONDS);
    WaitResult resultA = futureA.get(2, TimeUnit.SECONDS);

    assertThat(resultA.payload()).isEqualTo("{\"from\":\"a\"}");
    assertThat(resultB.payload()).isEqualTo("{\"from\":\"b\"}");
  }

  @Test
  void waitFor_entryCompletedForUnknownRef_shouldFailAllPending() throws Exception {
    String taskId = "task-unknown-1";
    int invocationCount = 1;

    CompletableFuture<WaitResult> future =
        CompletableFuture.supplyAsync(
            () ->
                waitChannel.waitFor(
                    taskId,
                    invocationCount,
                    List.of(WaitCondition.sleepFor(Duration.ofMinutes(1)))));

    fakeServer.awaitWaitForRequest(taskId, invocationCount, 2, TimeUnit.SECONDS);

    fakeServer.sendEntryCompleted("wrong-task", 99, 1L, 1L, null);

    assertThatThrownBy(() -> future.get(2, TimeUnit.SECONDS))
        .hasCauseInstanceOf(com.wxcount.hatchet.sdk.HatchetStateException.class)
        .hasMessageContaining("protocol violation")
        .hasMessageContaining("entry_completed for unknown ref");
  }

  @Test
  void waitFor_ackForUnknownRef_shouldFailAllPending() throws Exception {
    String taskId = "task-unknown-ack";
    int invocationCount = 1;

    CompletableFuture<WaitResult> future =
        CompletableFuture.supplyAsync(
            () ->
                waitChannel.waitFor(
                    taskId,
                    invocationCount,
                    List.of(WaitCondition.sleepFor(Duration.ofMinutes(1)))));

    fakeServer.awaitWaitForRequest(taskId, invocationCount, 2, TimeUnit.SECONDS);

    fakeServer.sendWaitForAck("wrong-task", 99, 1L, 1L);

    assertThatThrownBy(() -> future.get(2, TimeUnit.SECONDS))
        .hasCauseInstanceOf(com.wxcount.hatchet.sdk.HatchetStateException.class)
        .hasMessageContaining("protocol violation")
        .hasMessageContaining("wait_for_ack for unknown ref");
  }

  @Test
  void waitFor_duplicateKey_shouldThrowImmediately() throws Exception {
    String taskId = "task-dup";
    int invocationCount = 1;

    CompletableFuture<WaitResult> first =
        CompletableFuture.supplyAsync(
            () ->
                waitChannel.waitFor(
                    taskId,
                    invocationCount,
                    List.of(WaitCondition.sleepFor(Duration.ofMinutes(1)))));

    fakeServer.awaitWaitForRequest(taskId, invocationCount, 2, TimeUnit.SECONDS);

    assertThatThrownBy(
            () ->
                waitChannel.waitFor(
                    taskId,
                    invocationCount,
                    List.of(WaitCondition.sleepFor(Duration.ofMinutes(2)))))
        .isInstanceOf(com.wxcount.hatchet.sdk.HatchetStateException.class)
        .hasMessageContaining("duplicate wait_for");

    fakeServer.sendWaitForAck(taskId, invocationCount, 1L, 1L);
    fakeServer.sendEntryCompleted(taskId, invocationCount, 1L, 1L, null);
    first.get(2, TimeUnit.SECONDS);
  }

  @Test
  void start_doubleStart_shouldThrowHatchetStateException() {

    assertThatThrownBy(() -> waitChannel.start())
        .isInstanceOf(com.wxcount.hatchet.sdk.HatchetStateException.class)
        .hasMessageContaining("already started");
  }

  @Test
  void stop_thenStart_shouldAllowRestart() throws Exception {

    waitChannel.stop();

    waitChannel.start();
    fakeServer.awaitRegisterWorker();

    assertThatThrownBy(() -> waitChannel.start())
        .isInstanceOf(com.wxcount.hatchet.sdk.HatchetStateException.class)
        .hasMessageContaining("already started");
  }

  @Test
  void failAllPending_concurrentWithWaitFor_shouldNotLeaveOrphans() throws Exception {

    int threads = 20;
    CountDownLatch startLatch = new CountDownLatch(1);
    CountDownLatch doneLatch = new CountDownLatch(threads);
    List<CompletableFuture<?>> waiterFutures = new ArrayList<>();

    for (int i = 0; i < threads; i++) {
      final int idx = i;
      CompletableFuture<?> f =
          CompletableFuture.runAsync(
              () -> {
                try {
                  startLatch.await();
                  waitChannel.waitFor(
                      "concurrent-task-" + idx,
                      1,
                      List.of(WaitCondition.sleepFor(Duration.ofMinutes(1))));
                } catch (com.wxcount.hatchet.sdk.HatchetStateException e) {

                  org.slf4j.LoggerFactory.getLogger(V1DurableWaitChannelTest.class)
                      .atDebug()
                      .setCause(e)
                      .log("waitFor 以预期 HatchetStateException 退出（stopped）");
                } catch (IllegalStateException e) {

                  org.slf4j.LoggerFactory.getLogger(V1DurableWaitChannelTest.class)
                      .atDebug()
                      .setCause(e)
                      .log("waitFor 以预期 IllegalStateException 退出（stream half-closed 竞态）");
                } catch (InterruptedException e) {
                  Thread.currentThread().interrupt();
                } finally {
                  doneLatch.countDown();
                }
              });
      waiterFutures.add(f);
    }

    startLatch.countDown();
    waitChannel.stop();

    assertThat(doneLatch.await(5, TimeUnit.SECONDS)).isTrue();

    for (CompletableFuture<?> f : waiterFutures) {
      f.get(5, TimeUnit.SECONDS);
    }
  }

  @Test
  void waitFor_concurrentSend_doesNotDeadlockOrLoseMessages() throws Exception {
    int threads = 100;
    List<Thread> virtualThreads = new ArrayList<>();
    List<CompletableFuture<Void>> futures = new ArrayList<>();

    for (int i = 0; i < threads; i++) {
      final int idx = i;
      CompletableFuture<Void> f = new CompletableFuture<>();
      futures.add(f);
      Thread vt =
          Thread.startVirtualThread(
              () -> {
                try {
                  waitChannel.waitFor(
                      "concurrent-task-" + idx,
                      1,
                      List.of(WaitCondition.sleepFor(Duration.ofMinutes(1))));

                  f.completeExceptionally(
                      new AssertionError(
                          "waitFor should block waiting for ack, must not return early idx="
                              + idx));
                } catch (com.wxcount.hatchet.sdk.HatchetStateException | IllegalStateException e) {

                  f.complete(null);
                } catch (Throwable e) {
                  f.completeExceptionally(e);
                }
              });
      virtualThreads.add(vt);
    }

    long deadline = System.currentTimeMillis() + 5_000;
    while (System.currentTimeMillis() < deadline) {
      if (fakeServer.waitForRequests.size() == threads) {
        break;
      }
      Thread.sleep(10);
    }
    assertThat(fakeServer.waitForRequests.size())
        .as(
            "all 100 concurrent waitFor requests should be enqueued, none lost (proves the stream is alive and not deadlocked)")
        .isEqualTo(threads);

    waitChannel.stop();

    for (Thread vt : virtualThreads) {
      vt.join(5_000);
      assertThat(vt.isAlive())
          .as("virtual thread should exit within 5 seconds after stop (no deadlock)")
          .isFalse();
    }
    for (CompletableFuture<Void> f : futures) {
      f.get(5, TimeUnit.SECONDS);
    }
  }

  static final class FakeV1Dispatcher extends V1DispatcherGrpc.V1DispatcherImplBase {

    private final AtomicReference<StreamObserver<V1DispatcherProto.DurableTaskResponse>>
        responseObserverRef = new AtomicReference<>();
    private final CountDownLatch registerWorkerLatch = new CountDownLatch(1);
    private final ConcurrentHashMap<String, V1DispatcherProto.DurableTaskWaitForRequest>
        waitForRequests = new ConcurrentHashMap<>();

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

    void sendError(String taskId, int invocationCount, String message) {
      sendError(taskId, invocationCount, message, true);
    }

    void sendError(String taskId, int invocationCount, String message, boolean withRef) {
      StreamObserver<V1DispatcherProto.DurableTaskResponse> obs = responseObserverRef.get();
      if (obs == null) {
        throw new IllegalStateException("response observer not set");
      }
      V1DispatcherProto.DurableTaskErrorResponse.Builder builder =
          V1DispatcherProto.DurableTaskErrorResponse.newBuilder().setErrorMessage(message);
      if (withRef) {
        builder.setRef(
            V1DispatcherProto.DurableEventLogEntryRef.newBuilder()
                .setDurableTaskExternalId(taskId)
                .setInvocationCount(invocationCount)
                .build());
      }
      obs.onNext(
          V1DispatcherProto.DurableTaskResponse.newBuilder().setError(builder.build()).build());
    }

    void sendServerEvict(String taskId, int invocationCount, String reason) {
      StreamObserver<V1DispatcherProto.DurableTaskResponse> obs = responseObserverRef.get();
      if (obs == null) {
        throw new IllegalStateException("response observer not set");
      }
      obs.onNext(
          V1DispatcherProto.DurableTaskResponse.newBuilder()
              .setServerEvict(
                  V1DispatcherProto.DurableTaskServerEvictNotice.newBuilder()
                      .setDurableTaskExternalId(taskId)
                      .setInvocationCount(invocationCount)
                      .setReason(reason)
                      .build())
              .build());
    }
  }
}
