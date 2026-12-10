/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.dispatcher.DispatcherGrpc;
import com.hatchet.dispatcher.DispatcherProto;
import com.wxcount.hatchet.sdk.DurableContext;
import com.wxcount.hatchet.sdk.DurableTask;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.Workflow;
import io.grpc.ManagedChannel;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import io.grpc.testing.GrpcCleanupRule;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Rule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HatchetWorkerBootstrapRegisterTest {

  @Rule public final GrpcCleanupRule grpcCleanup = new GrpcCleanupRule();

  private FakeDispatcher fakeDispatcher;
  private ManagedChannel channel;
  private HatchetWorkerBootstrap bootstrap;

  @BeforeEach
  void setup() throws IOException {
    fakeDispatcher = new FakeDispatcher();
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
  }

  @AfterEach
  void teardown() {
    if (bootstrap != null) {
      bootstrap.close();
    }
  }

  @Test
  void register_shouldSendWorkerNameAndActionsAndServicesToEngine() {
    bootstrap.register(
        "knowledge-worker", List.of("knowledge:parse", "knowledge:embed"), List.of("default"));

    DispatcherProto.WorkerRegisterRequest captured = fakeDispatcher.lastRegisterRequest.get();
    assertThat(captured).isNotNull();
    assertThat(captured.getWorkerName()).isEqualTo("knowledge-worker");
    assertThat(captured.getActionsList()).containsExactly("knowledge:parse", "knowledge:embed");
    assertThat(captured.getServicesList()).containsExactly("default");
  }

  @Test
  void register_shouldStoreWorkerIdAndTenantIdFromResponse() {
    fakeDispatcher.nextWorkerId = "worker-xyz-123";
    fakeDispatcher.nextTenantId = "tenant-prod";

    HatchetWorkerBootstrap.RegisterResult result =
        bootstrap.register("any-worker", List.of("task:a"), List.of());

    assertThat(result.workerId()).isEqualTo("worker-xyz-123");
    assertThat(result.tenantId()).isEqualTo("tenant-prod");
    assertThat(result.workerName()).isEqualTo("any-worker");
    assertThat(bootstrap.getWorkerId()).isEqualTo("worker-xyz-123");
    assertThat(bootstrap.getTenantId()).isEqualTo("tenant-prod");
  }

  @Test
  void register_whenCalledTwice_shouldThrowStateException() {
    bootstrap.register("w1", List.of("task:a"), List.of());
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> bootstrap.register("w2", List.of("task:b"), List.of()))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("already registered");
  }

  @Test
  void register_withDurableBean_shouldReportDurableSlotConfig() {
    bootstrap.registerWorkflow(new FakeDurableWorkflow());

    bootstrap.register("durable-worker", List.of(), List.of());

    DispatcherProto.WorkerRegisterRequest captured = fakeDispatcher.lastRegisterRequest.get();
    assertThat(captured).isNotNull();
    assertThat(captured.getSlotConfigMap())
        .containsEntry("durable", 100)
        .containsEntry("default", 100);
    assertThat(captured.getActionsList()).containsExactly("fake:durable");
  }

  @Test
  void register_withoutDurableBean_shouldNotReportSlotConfig() {
    bootstrap.register("plain-worker", List.of("task:a"), List.of());

    DispatcherProto.WorkerRegisterRequest captured = fakeDispatcher.lastRegisterRequest.get();
    assertThat(captured).isNotNull();
    assertThat(captured.getSlotConfigMap()).isEmpty();
  }

  @Workflow(name = "fake-durable-workflow", version = "v1.0.0")
  static final class FakeDurableWorkflow {

    @DurableTask(actionId = "fake:durable", readableId = "fake-durable")
    public void handle(DurableContext ctx) {

    }
  }

  static final class FakeDispatcher extends DispatcherGrpc.DispatcherImplBase {

    final AtomicReference<DispatcherProto.WorkerRegisterRequest> lastRegisterRequest =
        new AtomicReference<>();
    volatile String nextWorkerId = "worker-default";
    volatile String nextTenantId = "tenant-default";

    @Override
    public void register(
        DispatcherProto.WorkerRegisterRequest request,
        StreamObserver<DispatcherProto.WorkerRegisterResponse> responseObserver) {
      lastRegisterRequest.set(request);
      responseObserver.onNext(
          DispatcherProto.WorkerRegisterResponse.newBuilder()
              .setTenantId(nextTenantId)
              .setWorkerId(nextWorkerId)
              .setWorkerName(request.getWorkerName())
              .build());
      responseObserver.onCompleted();
    }
  }
}
