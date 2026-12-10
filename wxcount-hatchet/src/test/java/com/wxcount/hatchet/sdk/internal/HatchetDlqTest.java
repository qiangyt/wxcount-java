/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.hatchet.v1.workflows.AdminServiceGrpc;
import com.hatchet.v1.workflows.AdminServiceGrpc.AdminServiceImplBase;
import com.hatchet.v1.workflows.V1WorkflowsProto.ReplayTasksRequest;
import com.hatchet.v1.workflows.V1WorkflowsProto.ReplayTasksResponse;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HatchetDlqTest {

  private Server server;
  private FakeAdminService service;
  private DlqClient client;

  @BeforeEach
  void setUp() throws IOException {
    service = new FakeAdminService();
    server =
        InProcessServerBuilder.forName("dlq-test")
            .addService(service)
            .directExecutor()
            .build()
            .start();
    client =
        new DlqClient(
            AdminServiceGrpc.newBlockingStub(
                InProcessChannelBuilder.forName("dlq-test").directExecutor().build()));
  }

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.shutdownNow();
    }
  }

  @Test
  void replay_validTaskId_shouldSendRpcAndReturnCount() {
    service.nextReplayedCount = 1;

    int replayed = client.replay("task-abc-001");

    assertThat(replayed).isEqualTo(1);
    assertThat(service.captured).hasSize(1);
    assertThat(service.captured.get(0).getExternalIdsList()).containsExactly("task-abc-001");
  }

  @Test
  void replay_nullId_shouldThrowWithoutRpc() {
    assertThatThrownBy(() -> client.replay(null)).isInstanceOf(HatchetArgumentException.class);
    assertThat(service.captured).isEmpty();
  }

  @Test
  void replay_blankId_shouldThrowWithoutRpc() {
    assertThatThrownBy(() -> client.replay("  ")).isInstanceOf(HatchetArgumentException.class);
    assertThat(service.captured).isEmpty();
  }

  @Test
  void replay_rpcFailure_shouldWrapInHatchetRpcException() {
    service.failNext = new RuntimeException("engine down");

    assertThatThrownBy(() -> client.replay("task-1"))
        .isInstanceOf(HatchetRpcException.class)
        .hasMessageContaining("replay task 'task-1' failed");
  }

  @Test
  void constructor_nullStub_shouldThrow() {
    assertThatThrownBy(() -> new DlqClient(null)).isInstanceOf(HatchetArgumentException.class);
  }

  static final class FakeAdminService extends AdminServiceImplBase {
    final List<ReplayTasksRequest> captured = new ArrayList<>();
    int nextReplayedCount = 0;
    RuntimeException failNext;

    @Override
    public void replayTasks(ReplayTasksRequest request, StreamObserver<ReplayTasksResponse> so) {
      captured.add(request);
      if (failNext != null) {
        so.onError(failNext);
        return;
      }
      ReplayTasksResponse.Builder b = ReplayTasksResponse.newBuilder();
      for (int i = 0; i < nextReplayedCount; i++) {
        b.addReplayedTasks("replayed-" + i);
      }
      so.onNext(b.build());
      so.onCompleted();
    }
  }
}
