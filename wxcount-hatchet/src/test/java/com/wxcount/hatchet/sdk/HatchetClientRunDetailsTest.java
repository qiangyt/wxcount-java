/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.hatchet.v1.workflows.AdminServiceGrpc;
import com.hatchet.v1.workflows.AdminServiceGrpc.AdminServiceImplBase;
import com.hatchet.v1.workflows.V1WorkflowsProto.GetRunDetailsRequest;
import com.hatchet.v1.workflows.V1WorkflowsProto.GetRunDetailsResponse;
import com.hatchet.v1.workflows.V1WorkflowsProto.RunStatus;
import com.hatchet.v1.workflows.V1WorkflowsProto.TaskRunDetail;
import com.hatchet.workflows.WorkflowServiceGrpc;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HatchetClientRunDetailsTest {

  private Server server;
  private FakeAdminService fakeAdmin;
  private HatchetClient client;

  @BeforeEach
  void setUp() throws IOException {
    fakeAdmin = new FakeAdminService();
    String serverName = InProcessServerBuilder.generateName();
    server =
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(fakeAdmin)
            .build()
            .start();
    client =
        new HatchetClient(
            WorkflowServiceGrpc.newBlockingV2Stub(
                InProcessChannelBuilder.forName(serverName).directExecutor().build()),
            AdminServiceGrpc.newBlockingV2Stub(
                InProcessChannelBuilder.forName(serverName).directExecutor().build()),
            new PojoStructMapper());
  }

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.shutdownNow();
    }
  }

  @Test
  void getRunDetails_shouldConvertTaskRunsAndEvictedFlags() {
    fakeAdmin.responseBuilder =
        GetRunDetailsResponse.newBuilder()
            .setStatus(RunStatus.RUNNING)
            .setIsEvicted(true)
            .setDone(false)
            .putTaskRuns(
                "task-evicted-1",
                TaskRunDetail.newBuilder()
                    .setExternalId("task-evicted-1")
                    .setReadableId("wait-step")
                    .setStatus(RunStatus.RUNNING)
                    .setIsEvicted(true)
                    .build())
            .putTaskRuns(
                "task-done-2",
                TaskRunDetail.newBuilder()
                    .setExternalId("task-done-2")
                    .setReadableId("spawn-step")
                    .setStatus(RunStatus.COMPLETED)
                    .setIsEvicted(false)
                    .build());

    RunDetailsDto details = client.getRunDetails("run-aaa-001");

    assertThat(fakeAdmin.capturedExternalId).isEqualTo("run-aaa-001");
    assertThat(details.runId()).isEqualTo("run-aaa-001");
    assertThat(details.status()).isEqualTo(HatchetRunStatus.RUNNING);
    assertThat(details.evicted()).isTrue();
    assertThat(details.done()).isFalse();
    assertThat(details.taskRuns()).hasSize(2);

    TaskRunDetailsDto evictedTask =
        details.taskRuns().stream()
            .filter(t -> "task-evicted-1".equals(t.taskExternalId()))
            .findFirst()
            .orElseThrow();
    assertThat(evictedTask.readableId()).isEqualTo("wait-step");
    assertThat(evictedTask.status()).isEqualTo(HatchetRunStatus.RUNNING);
    assertThat(evictedTask.evicted()).isTrue();

    TaskRunDetailsDto doneTask =
        details.taskRuns().stream()
            .filter(t -> "task-done-2".equals(t.taskExternalId()))
            .findFirst()
            .orElseThrow();
    assertThat(doneTask.readableId()).isEqualTo("spawn-step");
    assertThat(doneTask.status()).isEqualTo(HatchetRunStatus.COMPLETED);
    assertThat(doneTask.evicted()).isFalse();
  }

  @Test
  void getRunDetails_emptyTaskRuns_shouldReturnEmptyListAndNonEvicted() {
    fakeAdmin.responseBuilder =
        GetRunDetailsResponse.newBuilder()
            .setStatus(RunStatus.RUNNING)
            .setIsEvicted(false)
            .setDone(false);

    RunDetailsDto details = client.getRunDetails("run-bbb-002");

    assertThat(details.taskRuns()).isEmpty();
    assertThat(details.evicted()).isFalse();
  }

  @Test
  void getRunDetails_blankRunId_shouldThrowBeforeRpc() {
    assertThatThrownBy(() -> client.getRunDetails("")).isInstanceOf(HatchetArgumentException.class);
    assertThatThrownBy(() -> client.getRunDetails(null))
        .isInstanceOf(HatchetArgumentException.class);
    assertThat(fakeAdmin.capturedExternalId).isNull();
  }

  @Test
  void getRunDetails_rpcFailure_shouldThrowHatchetRpcException() {
    fakeAdmin.errorStatus = Status.INTERNAL.withDescription("engine boom");

    assertThatThrownBy(() -> client.getRunDetails("run-ccc-003"))
        .isInstanceOf(HatchetRpcException.class)
        .hasMessageContaining("run-ccc-003");
    assertThat(fakeAdmin.capturedExternalId).isEqualTo("run-ccc-003");
  }

  static final class FakeAdminService extends AdminServiceImplBase {

    String capturedExternalId;
    GetRunDetailsResponse.Builder responseBuilder;
    Status errorStatus;

    @Override
    public void getRunDetails(
        GetRunDetailsRequest request, StreamObserver<GetRunDetailsResponse> resp) {
      capturedExternalId = request.getExternalId();
      if (errorStatus != null) {
        resp.onError(errorStatus.asRuntimeException());
        return;
      }
      resp.onNext(responseBuilder.build());
      resp.onCompleted();
    }
  }
}
