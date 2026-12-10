/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.junit.Rule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class HatchetWorkerBootstrapListenTest {

  @Rule public final GrpcCleanupRule grpcCleanup = new GrpcCleanupRule();

  private FakeStreamingDispatcher fakeDispatcher;
  private ManagedChannel channel;
  private HatchetWorkerBootstrap bootstrap;

  @BeforeEach
  void setup() throws IOException {
    fakeDispatcher = new FakeStreamingDispatcher();
    String serverName = "hatchet-test-" + UUID.randomUUID();
    grpcCleanup.register(
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(fakeDispatcher)
            .build()
            .start());
    channel =
        grpcCleanup.register(InProcessChannelBuilder.forName(serverName).directExecutor().build());
    bootstrap = new HatchetWorkerBootstrap(channel);
    bootstrap.register("test-worker", List.of("task:a"), List.of());
  }

  @AfterEach
  void teardown() {
    if (bootstrap != null) {
      bootstrap.close();
    }
  }

  @Test
  void listen_whenServerPushesActions_shouldDispatchEachToVirtualThread() throws Exception {
    int actionCount = 3;
    CountDownLatch latch = new CountDownLatch(actionCount);
    ConcurrentHashMap<String, Thread> actionThreads = new ConcurrentHashMap<>();

    bootstrap.listen(
        action -> {
          actionThreads.put(action.getActionId(), Thread.currentThread());
          latch.countDown();
        });

    fakeDispatcher.pushActions(List.of("action-1", "action-2", "action-3"));

    assertThat(latch.await(5, TimeUnit.SECONDS)).as("all handlers should complete").isTrue();
    bootstrap.stopListen().get(2, TimeUnit.SECONDS);

    assertThat(actionThreads).hasSize(actionCount);
    actionThreads
        .values()
        .forEach(thread -> assertThat(thread.isVirtual()).as("virtual thread").isTrue());
    assertThat(actionThreads.keySet())
        .containsExactlyInAnyOrder("action-1", "action-2", "action-3");
  }

  @Test
  void listen_whenServerCompletes_shouldStopCallingHandler() throws Exception {
    CountDownLatch latch = new CountDownLatch(1);
    bootstrap.listen(action -> latch.countDown());

    fakeDispatcher.pushActions(List.of("only-action"));
    assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
    fakeDispatcher.completeStream();

    AtomicReference<String> receivedAfter = new AtomicReference<>();
    bootstrap.listen(action -> receivedAfter.set(action.getActionId()));
    await().atMost(500, TimeUnit.MILLISECONDS).untilAsserted(() -> {});
    assertThat(receivedAfter.get()).isNull();
  }

  static final class FakeStreamingDispatcher extends DispatcherGrpc.DispatcherImplBase {

    private final AtomicReference<StreamObserver<DispatcherProto.AssignedAction>> listenLatch =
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
    }

    void pushActions(List<String> actionIds) {
      StreamObserver<DispatcherProto.AssignedAction> obs = listenLatch.get();
      if (obs == null) {
        throw new IllegalStateException("listen not yet called by client");
      }
      for (String id : actionIds) {
        obs.onNext(
            DispatcherProto.AssignedAction.newBuilder()
                .setActionId(id)
                .setActionType(DispatcherProto.ActionType.START_STEP_RUN)
                .setTenantId("tenant-test")
                .build());
      }
    }

    void completeStream() {
      StreamObserver<DispatcherProto.AssignedAction> obs = listenLatch.get();
      if (obs != null) {
        obs.onCompleted();
      }
    }
  }
}
