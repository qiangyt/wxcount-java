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
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Rule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HatchetWorkerBootstrapShutdownTest {

  @Rule public final GrpcCleanupRule grpcCleanup = new GrpcCleanupRule();

  private ShutdownFakeDispatcher fakeDispatcher;
  private ManagedChannel channel;
  private HatchetWorkerBootstrap bootstrap;

  @BeforeEach
  void setup() throws IOException {
    fakeDispatcher = new ShutdownFakeDispatcher();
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
  void shutdownGracefully_whenHandlersInFlight_shouldWaitForAllToComplete() throws Exception {
    int n = 3;
    CountDownLatch latch = new CountDownLatch(n);
    AtomicInteger completed = new AtomicInteger(0);
    ConcurrentHashMap<String, Thread> threads = new ConcurrentHashMap<>();

    bootstrap.listen(
        action -> {
          threads.put(action.getActionId(), Thread.currentThread());
          try {
            Thread.sleep(100);
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
          }
          completed.incrementAndGet();
          latch.countDown();
        });
    bootstrap.startHeartbeat(Duration.ofMillis(50));

    fakeDispatcher.pushActions(List.of("a-1", "a-2", "a-3"));
    Thread.sleep(50);

    CompletableFuture<Void> drainFuture = bootstrap.shutdownGracefully(Duration.ofSeconds(5));
    drainFuture.get(10, TimeUnit.SECONDS);

    assertThat(completed.get()).isEqualTo(n);
    assertThat(bootstrap.isRegistered()).isFalse();
    assertThat(bootstrap.isListening()).isFalse();
    assertThat(bootstrap.getActiveVirtualThreadCount()).isZero();
    threads.values().forEach(t -> assertThat(t.isVirtual()).isTrue());
  }

  @Test
  void shutdownGracefully_afterShutdown_shouldNotAcceptNewActions() throws Exception {
    AtomicInteger received = new AtomicInteger(0);
    bootstrap.listen(action -> received.incrementAndGet());

    fakeDispatcher.pushActions(List.of("a-1"));
    Thread.sleep(150);

    bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);
    int countAtClose = received.get();

    fakeDispatcher.pushActionsRawPostClose(List.of("a-post-close"));
    Thread.sleep(200);
    assertThat(received.get()).isEqualTo(countAtClose);
  }

  static final class ShutdownFakeDispatcher extends DispatcherGrpc.DispatcherImplBase {

    private volatile StreamObserver<DispatcherProto.AssignedAction> listenObserver;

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
      this.listenObserver = responseObserver;
    }

    @Override
    public void heartbeat(
        DispatcherProto.HeartbeatRequest request,
        StreamObserver<DispatcherProto.HeartbeatResponse> responseObserver) {
      responseObserver.onNext(DispatcherProto.HeartbeatResponse.newBuilder().build());
      responseObserver.onCompleted();
    }

    void pushActions(List<String> ids) {
      StreamObserver<DispatcherProto.AssignedAction> obs = listenObserver;
      if (obs == null) return;
      for (String id : ids) {
        obs.onNext(
            DispatcherProto.AssignedAction.newBuilder()
                .setActionId(id)
                .setTenantId("tenant-test")
                .setActionType(DispatcherProto.ActionType.START_STEP_RUN)
                .build());
      }
    }

    void pushActionsRawPostClose(List<String> ids) {
      StreamObserver<DispatcherProto.AssignedAction> obs = listenObserver;
      if (obs == null) return;
      try {
        for (String id : ids) {
          obs.onNext(
              DispatcherProto.AssignedAction.newBuilder()
                  .setActionId(id)
                  .setTenantId("tenant-test")
                  .setActionType(DispatcherProto.ActionType.START_STEP_RUN)
                  .build());
        }
      } catch (RuntimeException ignored) {

        org.slf4j.LoggerFactory.getLogger(HatchetWorkerBootstrapShutdownTest.class)
            .atDebug()
            .setCause(ignored)
            .log("pushActionsRawPostClose 撞已关闭 observer（预期）");
      }
    }
  }
}
