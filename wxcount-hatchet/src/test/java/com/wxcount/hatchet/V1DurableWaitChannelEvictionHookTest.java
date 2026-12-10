/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.v1.dispatcher.V1DispatcherGrpc;
import com.hatchet.v1.dispatcher.V1DispatcherProto;
import com.wxcount.hatchet.sdk.HatchetRunEvictedException;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.WaitCondition;
import com.wxcount.hatchet.sdk.WaitResult;
import io.grpc.ManagedChannel;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import io.grpc.testing.GrpcCleanupRule;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Rule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class V1DurableWaitChannelEvictionHookTest {

  @Rule public final GrpcCleanupRule grpcCleanup = new GrpcCleanupRule();

  private HookFakeDispatcher fakeServer;
  private ManagedChannel channel;
  private V1DurableWaitChannel waitChannel;

  @BeforeEach
  void setup() throws Exception {
    fakeServer = new HookFakeDispatcher();
    String serverName = "hatchet-v1-hook-test-" + UUID.randomUUID();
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
    if (waitChannel != null) {
      waitChannel.stop();
    }
  }

  private V1DurableWaitChannel newChannelWithHook(DurableWaitHook hook) {
    V1DispatcherGrpc.V1DispatcherStub stub = V1DispatcherGrpc.newStub(channel);

    V1DurableWaitChannel ch = new V1DurableWaitChannel(stub, "worker-hook-test", hook);
    ch.start();
    return ch;
  }

  @Nested
  class HookInvokedOnNormalFlow {

    @Test
    void waitFor_sleepCondition_invokesOnWaitStartWithSleepKind() throws Exception {
      RecordingHook hook = new RecordingHook();
      waitChannel = newChannelWithHook(hook);

      String taskId = "task-sleep-hook";
      int invocationCount = 1;
      CompletableFuture<WaitResult> future =
          CompletableFuture.supplyAsync(
              () ->
                  waitChannel.waitFor(
                      taskId,
                      invocationCount,
                      List.of(WaitCondition.sleepFor(Duration.ofMinutes(5)))));

      DurableWaitEvent startEvent = hook.awaitStart(2, TimeUnit.SECONDS);
      assertThat(startEvent.taskId()).isEqualTo(taskId);
      assertThat(startEvent.invocationCount()).isEqualTo(invocationCount);
      assertThat(startEvent.waitKind()).isEqualTo("sleep");
      assertThat(startEvent.resourceId()).isEqualTo("sleep");

      fakeServer.sendWaitForAck(taskId, invocationCount);
      fakeServer.sendEntryCompleted(taskId, invocationCount, null);
      future.get(2, TimeUnit.SECONDS);

      DurableWaitEvent endEvent = hook.awaitEnd(2, TimeUnit.SECONDS);
      assertThat(endEvent.taskId()).isEqualTo(taskId);
      assertThat(endEvent.invocationCount()).isEqualTo(invocationCount);
    }

    @Test
    void waitFor_eventCondition_invokesOnWaitStartWithEventKey() throws Exception {
      RecordingHook hook = new RecordingHook();
      waitChannel = newChannelWithHook(hook);

      String taskId = "task-event-hook";
      String eventKey = "user:signup";
      CompletableFuture<WaitResult> future =
          CompletableFuture.supplyAsync(
              () -> waitChannel.waitFor(taskId, 1, List.of(WaitCondition.event(eventKey))));

      DurableWaitEvent startEvent = hook.awaitStart(2, TimeUnit.SECONDS);
      assertThat(startEvent.waitKind()).isEqualTo(eventKey);
      assertThat(startEvent.resourceId()).isEqualTo(eventKey);

      String payload = "{\"CREATE\": {\"" + eventKey + "\": [{\"ok\":true}]}}";
      fakeServer.sendWaitForAck(taskId, 1);
      fakeServer.sendEntryCompleted(taskId, 1, payload.getBytes(StandardCharsets.UTF_8));
      future.get(2, TimeUnit.SECONDS);

      hook.awaitEnd(2, TimeUnit.SECONDS);
    }
  }

  @Nested
  class HookInvokedOnExceptionFlow {

    @Test
    void waitFor_engineError_stillInvokesOnWaitEnd() throws Exception {
      RecordingHook hook = new RecordingHook();
      waitChannel = newChannelWithHook(hook);

      String taskId = "task-error-hook";
      CompletableFuture<WaitResult> future =
          CompletableFuture.supplyAsync(
              () ->
                  waitChannel.waitFor(
                      taskId, 1, List.of(WaitCondition.sleepFor(Duration.ofMinutes(1)))));

      hook.awaitStart(2, TimeUnit.SECONDS);
      fakeServer.awaitWaitForRequest(taskId, 1, 2, TimeUnit.SECONDS);
      fakeServer.sendError(taskId, 1, "engine boom");

      assertThatThrownBy(() -> future.get(2, TimeUnit.SECONDS))
          .hasCauseInstanceOf(HatchetStateException.class);

      DurableWaitEvent endEvent = hook.awaitEnd(2, TimeUnit.SECONDS);
      assertThat(endEvent.taskId()).isEqualTo(taskId);
      assertThat(endEvent.invocationCount()).isEqualTo(1);
    }

    @Test
    void waitFor_serverEvict_stillInvokesOnWaitEnd() throws Exception {
      RecordingHook hook = new RecordingHook();
      waitChannel = newChannelWithHook(hook);

      String taskId = "task-evict-hook";
      CompletableFuture<WaitResult> future =
          CompletableFuture.supplyAsync(
              () ->
                  waitChannel.waitFor(
                      taskId, 1, List.of(WaitCondition.sleepFor(Duration.ofMinutes(1)))));

      hook.awaitStart(2, TimeUnit.SECONDS);
      fakeServer.awaitWaitForRequest(taskId, 1, 2, TimeUnit.SECONDS);
      fakeServer.sendServerEvict(taskId, 1, "stale invocation");

      assertThatThrownBy(() -> future.get(2, TimeUnit.SECONDS))
          .hasCauseInstanceOf(HatchetRunEvictedException.class);

      hook.awaitEnd(2, TimeUnit.SECONDS);
    }

    @Test
    void waitFor_serverEvict_invokesOnServerEvictHook() throws Exception {
      RecordingHook hook = new RecordingHook();
      waitChannel = newChannelWithHook(hook);

      String taskId = "task-serverevict-hook";
      int invocationCount = 1;
      CompletableFuture<WaitResult> future =
          CompletableFuture.supplyAsync(
              () ->
                  waitChannel.waitFor(
                      taskId,
                      invocationCount,
                      List.of(WaitCondition.sleepFor(Duration.ofMinutes(1)))));

      hook.awaitStart(2, TimeUnit.SECONDS);
      fakeServer.awaitWaitForRequest(taskId, invocationCount, 2, TimeUnit.SECONDS);
      fakeServer.sendServerEvict(taskId, invocationCount, "ttl expired");

      assertThatThrownBy(() -> future.get(2, TimeUnit.SECONDS))
          .hasCauseInstanceOf(HatchetRunEvictedException.class);

      DurableWaitEvent evictEvent = hook.awaitServerEvict(2, TimeUnit.SECONDS);
      assertThat(evictEvent.taskId())
          .as("onServerEvict should carry the taskId pushed by server_evict")
          .isEqualTo(taskId);
      assertThat(evictEvent.invocationCount())
          .as("onServerEvict should carry the invocationCount pushed by server_evict")
          .isEqualTo(invocationCount);

      DurableWaitEvent endEvent = hook.awaitEnd(2, TimeUnit.SECONDS);
      assertThat(endEvent.taskId()).isEqualTo(taskId);
    }
  }

  @Nested
  class HookNullBackwardCompat {

    @Test
    void waitFor_nullHook_worksBackwardCompatibly() throws Exception {

      V1DispatcherGrpc.V1DispatcherStub stub = V1DispatcherGrpc.newStub(channel);
      waitChannel = new V1DurableWaitChannel(stub, "worker-no-hook");
      waitChannel.start();

      String taskId = "task-no-hook";
      CompletableFuture<WaitResult> future =
          CompletableFuture.supplyAsync(
              () ->
                  waitChannel.waitFor(
                      taskId, 1, List.of(WaitCondition.sleepFor(Duration.ofMinutes(1)))));

      fakeServer.awaitWaitForRequest(taskId, 1, 2, TimeUnit.SECONDS);
      fakeServer.sendWaitForAck(taskId, 1);
      fakeServer.sendEntryCompleted(taskId, 1, null);

      WaitResult result = future.get(2, TimeUnit.SECONDS);
      assertThat(result.type()).isEqualTo(WaitResult.Type.SLEEP);
    }

    @Test
    void waitFor_explicitNullHook_worksWithoutNpe() throws Exception {
      waitChannel = newChannelWithHook(null);

      String taskId = "task-explicit-null";
      CompletableFuture<WaitResult> future =
          CompletableFuture.supplyAsync(
              () ->
                  waitChannel.waitFor(
                      taskId, 1, List.of(WaitCondition.sleepFor(Duration.ofMinutes(1)))));

      fakeServer.awaitWaitForRequest(taskId, 1, 2, TimeUnit.SECONDS);
      fakeServer.sendWaitForAck(taskId, 1);
      fakeServer.sendEntryCompleted(taskId, 1, null);

      WaitResult result = future.get(2, TimeUnit.SECONDS);
      assertThat(result.type()).isEqualTo(WaitResult.Type.SLEEP);
    }
  }

  @Nested
  class InterruptedWait {

    @Test
    void waitFor_interruptedWhileEvicting_throwsHatchetRunEvictedException() throws Exception {
      RecordingHook hook = new RecordingHook();
      waitChannel = newChannelWithHook(hook);

      String taskId = "task-evicting-interrupt";
      int invocationCount = 3;
      AtomicReference<Throwable> thrown = new AtomicReference<>();
      AtomicReference<Boolean> interruptedAfter = new AtomicReference<>();
      Thread waiter = startUnackedWaiter(taskId, invocationCount, thrown, interruptedAfter);
      hook.awaitStart(2, TimeUnit.SECONDS);
      assertThat(fakeServer.awaitWaitForRequest(taskId, invocationCount, 2, TimeUnit.SECONDS))
          .isNotNull();

      hook.setEvicting(true);
      waiter.interrupt();

      waiter.join(2000);
      assertThat(waiter.isAlive()).as("the interrupted wait should have returned").isFalse();
      assertThat(thrown.get()).isExactlyInstanceOf(HatchetRunEvictedException.class);
      assertThat(thrown.get()).hasCauseInstanceOf(InterruptedException.class);
      assertThat(hook.evictingQueries)
          .as("the channel must ask about the wait that was interrupted")
          .containsExactly(taskId + ":" + invocationCount);

      assertThat(hook.awaitEnd(2, TimeUnit.SECONDS).taskId()).isEqualTo(taskId);
      assertThat(interruptedAfter.get())
          .as("waitFor must leave the thread's interrupt flag set for its caller")
          .isTrue();
    }

    @Test
    void waitFor_interruptedWhileNotEvicting_throwsHatchetStateException() throws Exception {
      RecordingHook hook = new RecordingHook();
      waitChannel = newChannelWithHook(hook);

      String taskId = "task-not-evicting-interrupt";
      int invocationCount = 2;
      AtomicReference<Throwable> thrown = new AtomicReference<>();
      AtomicReference<Boolean> interruptedAfter = new AtomicReference<>();
      Thread waiter = startUnackedWaiter(taskId, invocationCount, thrown, interruptedAfter);
      hook.awaitStart(2, TimeUnit.SECONDS);
      assertThat(fakeServer.awaitWaitForRequest(taskId, invocationCount, 2, TimeUnit.SECONDS))
          .isNotNull();

      waiter.interrupt();

      waiter.join(2000);
      assertThat(waiter.isAlive()).as("the interrupted wait should have returned").isFalse();
      assertThat(thrown.get())
          .isInstanceOf(HatchetStateException.class)
          .hasMessageStartingWith("waitFor interrupted for key=" + taskId + ":" + invocationCount)
          .hasCauseInstanceOf(InterruptedException.class);
      hook.awaitEnd(2, TimeUnit.SECONDS);
      assertThat(interruptedAfter.get())
          .as("waitFor must leave the thread's interrupt flag set for its caller")
          .isTrue();
    }

    @Test
    void waitFor_interruptedWithDefaultIsEvicting_throwsHatchetStateException() throws Exception {
      CountDownLatch started = new CountDownLatch(1);
      CountDownLatch ended = new CountDownLatch(1);

      DurableWaitHook defaultHook =
          new DurableWaitHook() {
            @Override
            public void onWaitStart(
                String taskId, int invocationCount, String waitKind, String resourceId) {
              started.countDown();
            }

            @Override
            public void onWaitEnd(String taskId, int invocationCount) {
              ended.countDown();
            }
          };
      waitChannel = newChannelWithHook(defaultHook);

      String taskId = "task-default-is-evicting-interrupt";
      int invocationCount = 2;
      AtomicReference<Throwable> thrown = new AtomicReference<>();
      AtomicReference<Boolean> interruptedAfter = new AtomicReference<>();
      Thread waiter = startUnackedWaiter(taskId, invocationCount, thrown, interruptedAfter);
      assertThat(started.await(2, TimeUnit.SECONDS)).as("onWaitStart was invoked").isTrue();
      assertThat(fakeServer.awaitWaitForRequest(taskId, invocationCount, 2, TimeUnit.SECONDS))
          .isNotNull();

      waiter.interrupt();

      waiter.join(2000);
      assertThat(waiter.isAlive()).as("the interrupted wait should have returned").isFalse();
      assertThat(thrown.get())
          .isExactlyInstanceOf(HatchetStateException.class)
          .hasMessageStartingWith("waitFor interrupted for key=" + taskId + ":" + invocationCount)
          .hasCauseInstanceOf(InterruptedException.class);

      assertThat(ended.await(2, TimeUnit.SECONDS)).as("onWaitEnd was invoked").isTrue();
      assertThat(interruptedAfter.get())
          .as("waitFor must leave the thread's interrupt flag set for its caller")
          .isTrue();
    }

    private Thread startUnackedWaiter(
        String taskId,
        int invocationCount,
        AtomicReference<Throwable> thrown,
        AtomicReference<Boolean> interruptedAfter) {
      return Thread.ofVirtual()
          .start(
              () -> {
                try {
                  waitChannel.waitFor(
                      taskId,
                      invocationCount,
                      List.of(WaitCondition.sleepFor(Duration.ofMinutes(1))));
                } catch (Throwable t) {
                  thrown.set(t);
                } finally {
                  interruptedAfter.set(Thread.currentThread().isInterrupted());
                }
              });
    }
  }

  static final class RecordingHook implements DurableWaitHook {
    private final CountDownLatch startLatch = new CountDownLatch(1);
    private final CountDownLatch endLatch = new CountDownLatch(1);
    private final CountDownLatch serverEvictLatch = new CountDownLatch(1);
    private final AtomicReference<DurableWaitEvent> startEvent = new AtomicReference<>();
    private final AtomicReference<DurableWaitEvent> endEvent = new AtomicReference<>();
    private final AtomicReference<DurableWaitEvent> serverEvictEvent = new AtomicReference<>();
    private final AtomicBoolean evicting = new AtomicBoolean(false);
    private final List<String> evictingQueries = new CopyOnWriteArrayList<>();

    @Override
    public void onWaitStart(
        String taskId, int invocationCount, String waitKind, String resourceId) {
      startEvent.set(new DurableWaitEvent(taskId, invocationCount, waitKind, resourceId));
      startLatch.countDown();
    }

    @Override
    public void onWaitEnd(String taskId, int invocationCount) {
      endEvent.set(new DurableWaitEvent(taskId, invocationCount, null, null));
      endLatch.countDown();
    }

    @Override
    public void onServerEvict(String taskId, int invocationCount) {
      serverEvictEvent.set(new DurableWaitEvent(taskId, invocationCount, null, null));
      serverEvictLatch.countDown();
    }

    @Override
    public boolean isEvicting(String taskId, int invocationCount) {
      evictingQueries.add(taskId + ":" + invocationCount);
      return evicting.get();
    }

    void setEvicting(boolean value) {
      evicting.set(value);
    }

    DurableWaitEvent awaitStart(long timeout, TimeUnit unit) throws InterruptedException {
      if (!startLatch.await(timeout, unit)) {
        throw new AssertionError("onWaitStart was not invoked within timeout");
      }
      return startEvent.get();
    }

    DurableWaitEvent awaitEnd(long timeout, TimeUnit unit) throws InterruptedException {
      if (!endLatch.await(timeout, unit)) {
        throw new AssertionError("onWaitEnd was not invoked within timeout");
      }
      return endEvent.get();
    }

    DurableWaitEvent awaitServerEvict(long timeout, TimeUnit unit) throws InterruptedException {
      if (!serverEvictLatch.await(timeout, unit)) {
        throw new AssertionError("onServerEvict was not invoked within timeout");
      }
      return serverEvictEvent.get();
    }
  }

  record DurableWaitEvent(String taskId, int invocationCount, String waitKind, String resourceId) {}

  static final class HookFakeDispatcher extends V1DispatcherGrpc.V1DispatcherImplBase {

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

    @SuppressWarnings("BusyWait")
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

    void sendWaitForAck(String taskId, int invocationCount) {
      responseObserverRef
          .get()
          .onNext(
              V1DispatcherProto.DurableTaskResponse.newBuilder()
                  .setWaitForAck(
                      V1DispatcherProto.DurableTaskEventWaitForAckResponse.newBuilder()
                          .setRef(
                              V1DispatcherProto.DurableEventLogEntryRef.newBuilder()
                                  .setDurableTaskExternalId(taskId)
                                  .setInvocationCount(invocationCount)
                                  .setBranchId(1L)
                                  .setNodeId(1L)
                                  .build())
                          .build())
                  .build());
    }

    void sendEntryCompleted(String taskId, int invocationCount, byte[] payload) {
      V1DispatcherProto.DurableTaskEventLogEntryCompletedResponse.Builder builder =
          V1DispatcherProto.DurableTaskEventLogEntryCompletedResponse.newBuilder()
              .setRef(
                  V1DispatcherProto.DurableEventLogEntryRef.newBuilder()
                      .setDurableTaskExternalId(taskId)
                      .setInvocationCount(invocationCount)
                      .setBranchId(1L)
                      .setNodeId(1L)
                      .build());
      if (payload != null) {
        builder.setPayload(com.google.protobuf.ByteString.copyFrom(payload));
      }
      responseObserverRef
          .get()
          .onNext(
              V1DispatcherProto.DurableTaskResponse.newBuilder()
                  .setEntryCompleted(builder.build())
                  .build());
    }

    void sendError(String taskId, int invocationCount, String message) {
      responseObserverRef
          .get()
          .onNext(
              V1DispatcherProto.DurableTaskResponse.newBuilder()
                  .setError(
                      V1DispatcherProto.DurableTaskErrorResponse.newBuilder()
                          .setErrorMessage(message)
                          .setRef(
                              V1DispatcherProto.DurableEventLogEntryRef.newBuilder()
                                  .setDurableTaskExternalId(taskId)
                                  .setInvocationCount(invocationCount)
                                  .build())
                          .build())
                  .build());
    }

    void sendServerEvict(String taskId, int invocationCount, String reason) {
      responseObserverRef
          .get()
          .onNext(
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
