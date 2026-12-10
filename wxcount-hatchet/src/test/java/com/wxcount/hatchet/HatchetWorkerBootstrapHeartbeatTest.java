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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Rule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class HatchetWorkerBootstrapHeartbeatTest {

  @Rule public final GrpcCleanupRule grpcCleanup = new GrpcCleanupRule();

  private HeartbeatFakeDispatcher fakeDispatcher;
  private ManagedChannel channel;
  private HatchetWorkerBootstrap bootstrap;

  @BeforeEach
  void setup() throws IOException {
    fakeDispatcher = new HeartbeatFakeDispatcher();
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
      bootstrap.stopHeartbeat();
      bootstrap.close();
    }
  }

  @Test
  void startHeartbeat_shouldSendAtFixedRate() {
    bootstrap.startHeartbeat(Duration.ofMillis(100));

    await().atMost(2, TimeUnit.SECONDS).until(() -> fakeDispatcher.heartbeatCount.get() >= 5);

    bootstrap.stopHeartbeat();
    int countAtStop = fakeDispatcher.heartbeatCount.get();
    assertThat(countAtStop).isGreaterThanOrEqualTo(5);
  }

  @Test
  void startHeartbeat_shouldIncludeWorkerIdInRequest() {
    bootstrap.startHeartbeat(Duration.ofMillis(50));

    await()
        .atMost(2, TimeUnit.SECONDS)
        .until(() -> !fakeDispatcher.lastWorkerIdPerHeartbeat.isEmpty());

    bootstrap.stopHeartbeat();
    assertThat(fakeDispatcher.lastWorkerIdPerHeartbeat.values())
        .allSatisfy(workerId -> assertThat(workerId).isEqualTo("worker-test"));
  }

  @Test
  void startHeartbeat_shouldIncludeHeartbeatAtTimestamp() {
    bootstrap.startHeartbeat(Duration.ofMillis(50));

    await()
        .atMost(2, TimeUnit.SECONDS)
        .until(() -> fakeDispatcher.lastHeartbeatAtSeconds.get() > 0);

    bootstrap.stopHeartbeat();
    assertThat(fakeDispatcher.lastHeartbeatAtSeconds.get()).isGreaterThan(0L);
  }

  @Test
  void stopHeartbeat_shouldStopSending() throws Exception {
    bootstrap.startHeartbeat(Duration.ofMillis(50));
    await().atMost(2, TimeUnit.SECONDS).until(() -> fakeDispatcher.heartbeatCount.get() >= 3);
    bootstrap.stopHeartbeat();
    int countAtStop = fakeDispatcher.heartbeatCount.get();

    Thread.sleep(400);
    int countAfter = fakeDispatcher.heartbeatCount.get();
    assertThat(countAfter - countAtStop).isLessThanOrEqualTo(1);
  }

  static final class HeartbeatFakeDispatcher extends DispatcherGrpc.DispatcherImplBase {

    final AtomicInteger heartbeatCount = new AtomicInteger(0);
    final ConcurrentHashMap<Integer, String> lastWorkerIdPerHeartbeat = new ConcurrentHashMap<>();
    final AtomicLong lastHeartbeatAtSeconds = new AtomicLong(0L);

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
    public void heartbeat(
        DispatcherProto.HeartbeatRequest request,
        StreamObserver<DispatcherProto.HeartbeatResponse> responseObserver) {
      int n = heartbeatCount.incrementAndGet();
      lastWorkerIdPerHeartbeat.put(n, request.getWorkerId());
      if (request.hasHeartbeatAt()) {
        lastHeartbeatAtSeconds.set(request.getHeartbeatAt().getSeconds());
      }
      responseObserver.onNext(DispatcherProto.HeartbeatResponse.newBuilder().build());
      responseObserver.onCompleted();
    }
  }
}
