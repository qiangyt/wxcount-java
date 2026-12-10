/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.dispatcher.DispatcherGrpc;
import com.hatchet.dispatcher.DispatcherProto;
import com.hatchet.v1.dispatcher.V1DispatcherGrpc;
import com.hatchet.v1.dispatcher.V1DispatcherProto;
import io.grpc.ManagedChannel;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HatchetWorkerBootstrapV1StreamTest {

  @Rule public final GrpcCleanupRule grpcCleanup = new GrpcCleanupRule();

  private FakeCombinedDispatcher fakeServer;
  private ManagedChannel channel;
  private HatchetWorkerBootstrap bootstrap;

  @BeforeEach
  void setup() throws IOException {
    fakeServer = new FakeCombinedDispatcher();
    String serverName = "hatchet-combined-test-" + UUID.randomUUID();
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
    bootstrap.register("test-worker", List.of("task:a"), List.of());
  }

  @AfterEach
  void teardown() {
    if (bootstrap != null) {
      bootstrap.close();
    }
  }

  @Test
  void v1Stream_shouldSendRegisterWorker_andReceiveAck() throws Exception {

    bootstrap.listen(action -> {});

    assertThat(fakeServer.awaitV1RegisterWorker(2, TimeUnit.SECONDS)).isTrue();
    assertThat(fakeServer.getV1RegisteredWorkerId()).isEqualTo("worker-test");
  }

  @Test
  void v0ListenAndV1Stream_shouldCoexist() throws Exception {
    CountDownLatch v0Latch = new CountDownLatch(1);
    bootstrap.listen(action -> v0Latch.countDown());

    fakeServer.pushV0Action("task:a");
    assertThat(v0Latch.await(2, TimeUnit.SECONDS)).isTrue();

    assertThat(fakeServer.awaitV1RegisterWorker(2, TimeUnit.SECONDS)).isTrue();
  }

  @Test
  void stopListen_shouldCloseV1Stream() throws Exception {
    bootstrap.listen(action -> {});
    assertThat(fakeServer.awaitV1RegisterWorker(2, TimeUnit.SECONDS)).isTrue();

    bootstrap.stopListen().get(2, TimeUnit.SECONDS);

    assertThat(fakeServer.awaitV1StreamClosed(2, TimeUnit.SECONDS)).isTrue();
  }

  @Test
  void v1NotImplemented_shouldAllowV0Listen() throws Exception {

    FakeV0OnlyDispatcher v0Only = new FakeV0OnlyDispatcher();
    String serverName = "hatchet-v0-only-" + UUID.randomUUID();
    grpcCleanup.register(
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(v0Only)
            .build()
            .start());
    ManagedChannel v0Channel =
        grpcCleanup.register(InProcessChannelBuilder.forName(serverName).directExecutor().build());
    HatchetWorkerBootstrap v0Bootstrap = new HatchetWorkerBootstrap(v0Channel);
    v0Bootstrap.register("test-worker", List.of("task:a"), List.of());

    CountDownLatch latch = new CountDownLatch(1);
    v0Bootstrap.listen(action -> latch.countDown());

    v0Only.pushV0Action("task:a");
    assertThat(latch.await(2, TimeUnit.SECONDS)).isTrue();
    v0Bootstrap.close();
  }

  @Test
  void v1Unavailable_shouldThrowStatusRuntimeException() throws Exception {

    FakeV1UnavailableDispatcher v1Unavailable = new FakeV1UnavailableDispatcher();
    String serverName = "hatchet-v1-unavailable-" + UUID.randomUUID();
    grpcCleanup.register(
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(v1Unavailable)
            .addService(V1DispatcherGrpc.bindService(v1Unavailable))
            .build()
            .start());
    ManagedChannel badChannel =
        grpcCleanup.register(InProcessChannelBuilder.forName(serverName).directExecutor().build());
    HatchetWorkerBootstrap badBootstrap = new HatchetWorkerBootstrap(badChannel);
    badBootstrap.register("test-worker", List.of("task:a"), List.of());

    assertThatThrownBy(() -> badBootstrap.listen(action -> {}))
        .isInstanceOf(StatusRuntimeException.class)
        .satisfies(
            ex -> {
              StatusRuntimeException sre = (StatusRuntimeException) ex;
              assertThat(sre.getStatus().getCode()).isEqualTo(Status.Code.UNAVAILABLE);
            });
    badBootstrap.close();
  }

  static final class FakeV1UnavailableDispatcher extends DispatcherGrpc.DispatcherImplBase
      implements V1DispatcherGrpc.AsyncService {

    private final AtomicReference<StreamObserver<DispatcherProto.AssignedAction>> v0ListenRef =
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
      v0ListenRef.set(responseObserver);
    }

    @Override
    public StreamObserver<V1DispatcherProto.DurableTaskRequest> durableTask(
        StreamObserver<V1DispatcherProto.DurableTaskResponse> responseObserver) {
      responseObserver.onError(
          new StatusRuntimeException(Status.UNAVAILABLE.withDescription("v1 not ready")));
      return new StreamObserver<>() {
        @Override
        public void onNext(V1DispatcherProto.DurableTaskRequest request) {}

        @Override
        public void onError(Throwable t) {}

        @Override
        public void onCompleted() {}
      };
    }
  }

  static final class FakeCombinedDispatcher extends DispatcherGrpc.DispatcherImplBase
      implements V1DispatcherGrpc.AsyncService {

    private final AtomicReference<StreamObserver<DispatcherProto.AssignedAction>> v0ListenRef =
        new AtomicReference<>();
    private final AtomicReference<StreamObserver<V1DispatcherProto.DurableTaskResponse>>
        v1ResponseRef = new AtomicReference<>();
    private final CountDownLatch v1RegisterLatch = new CountDownLatch(1);
    private final CountDownLatch v1StreamClosedLatch = new CountDownLatch(1);
    private final AtomicReference<String> v1WorkerId = new AtomicReference<>();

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
      v0ListenRef.set(responseObserver);
    }

    void pushV0Action(String actionId) {
      StreamObserver<DispatcherProto.AssignedAction> obs = v0ListenRef.get();
      if (obs == null) {
        throw new IllegalStateException("v0 listen not yet called");
      }
      obs.onNext(
          DispatcherProto.AssignedAction.newBuilder()
              .setActionId(actionId)
              .setActionType(DispatcherProto.ActionType.START_STEP_RUN)
              .setTenantId("tenant-test")
              .build());
    }

    @Override
    public StreamObserver<V1DispatcherProto.DurableTaskRequest> durableTask(
        StreamObserver<V1DispatcherProto.DurableTaskResponse> responseObserver) {
      v1ResponseRef.set(responseObserver);
      return new StreamObserver<>() {
        @Override
        public void onNext(V1DispatcherProto.DurableTaskRequest request) {
          if (request.hasRegisterWorker()) {
            v1WorkerId.set(request.getRegisterWorker().getWorkerId());
            responseObserver.onNext(
                V1DispatcherProto.DurableTaskResponse.newBuilder()
                    .setRegisterWorker(
                        V1DispatcherProto.DurableTaskResponseRegisterWorker.newBuilder()
                            .setWorkerId(request.getRegisterWorker().getWorkerId())
                            .build())
                    .build());
            v1RegisterLatch.countDown();
          }
        }

        @Override
        public void onError(Throwable t) {
          v1StreamClosedLatch.countDown();
        }

        @Override
        public void onCompleted() {
          v1StreamClosedLatch.countDown();
        }
      };
    }

    boolean awaitV1RegisterWorker(long timeout, TimeUnit unit) throws InterruptedException {
      return v1RegisterLatch.await(timeout, unit);
    }

    boolean awaitV1StreamClosed(long timeout, TimeUnit unit) throws InterruptedException {
      return v1StreamClosedLatch.await(timeout, unit);
    }

    String getV1RegisteredWorkerId() {
      return v1WorkerId.get();
    }
  }

  static final class FakeV0OnlyDispatcher extends DispatcherGrpc.DispatcherImplBase {

    private final AtomicReference<StreamObserver<DispatcherProto.AssignedAction>> v0ListenRef =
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
      v0ListenRef.set(responseObserver);
    }

    void pushV0Action(String actionId) {
      StreamObserver<DispatcherProto.AssignedAction> obs = v0ListenRef.get();
      if (obs == null) {
        throw new IllegalStateException("v0 listen not yet called");
      }
      obs.onNext(
          DispatcherProto.AssignedAction.newBuilder()
              .setActionId(actionId)
              .setActionType(DispatcherProto.ActionType.START_STEP_RUN)
              .setTenantId("tenant-test")
              .build());
    }
  }
}
