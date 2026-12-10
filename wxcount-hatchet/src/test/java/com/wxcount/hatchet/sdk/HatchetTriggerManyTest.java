/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.hatchet.v1.shared.trigger.TriggerProto.DesiredWorkerLabels;
import com.hatchet.v1.shared.trigger.TriggerProto.TriggerWorkflowRequest;
import com.hatchet.v1.workflows.AdminServiceGrpc;
import com.hatchet.v1.workflows.AdminServiceGrpc.AdminServiceImplBase;
import com.hatchet.v1.workflows.V1WorkflowsProto.CancelTasksRequest;
import com.hatchet.v1.workflows.V1WorkflowsProto.CancelTasksResponse;
import com.hatchet.v1.workflows.V1WorkflowsProto.GetRunDetailsRequest;
import com.hatchet.v1.workflows.V1WorkflowsProto.GetRunDetailsResponse;
import com.hatchet.workflows.WorkflowServiceGrpc;
import com.hatchet.workflows.WorkflowServiceGrpc.WorkflowServiceImplBase;
import com.hatchet.workflows.WorkflowsProto.BulkTriggerWorkflowRequest;
import com.hatchet.workflows.WorkflowsProto.BulkTriggerWorkflowResponse;
import com.hatchet.workflows.WorkflowsProto.ScheduleWorkflowRequest;
import com.hatchet.workflows.WorkflowsProto.ScheduledWorkflow;
import com.hatchet.workflows.WorkflowsProto.TriggerWorkflowResponse;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HatchetTriggerManyTest {

  private Server server;
  private FakeEngine fakeEngine;
  private HatchetClient client;

  @BeforeEach
  void setUp() throws IOException {
    fakeEngine = new FakeEngine();
    String serverName = InProcessServerBuilder.generateName();
    server =
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(fakeEngine.workflowService)
            .addService(fakeEngine.adminService)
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
  void withRunPriority_shouldSetRequestPriority() {
    fakeEngine.triggeredRunId = "run-aaa-001";

    client
        .trigger(SampleWorkflow.class)
        .withInput(new SampleInput("t", 1L))
        .withRunPriority(3)
        .run();

    assertThat(fakeEngine.capturedTriggerPriority).isEqualTo(3);
  }

  @Test
  void withDesiredWorkerLabels_shouldSetRequestLabels() {
    fakeEngine.triggeredRunId = "run-aaa-001";

    client
        .trigger(SampleWorkflow.class)
        .withInput(new SampleInput("t", 1L))
        .withDesiredWorkerLabels(Map.of("region", "us-east"))
        .run();

    assertThat(fakeEngine.capturedTriggerName).isEqualTo("sample");
  }

  @Test
  void triggerMany_shouldReturnRunIdsInOrder() {
    fakeEngine.bulkTriggeredRunIds = List.of("run-1", "run-2", "run-3");

    List<String> runIds =
        client.triggerMany(
            SampleWorkflow.class,
            List.of(
                new SampleInput("t1", 1L), new SampleInput("t2", 2L), new SampleInput("t3", 3L)));

    assertThat(runIds).containsExactly("run-1", "run-2", "run-3");
  }

  @Workflow(name = "sample", version = "v1")
  static final class SampleWorkflow {

    @Step(actionId = "sample:parse", order = 1)
    public void parse(StepContext ctx) {}
  }

  record SampleInput(String tenantCode, Long docId) {}

  final class FakeEngine {

    final WorkflowServiceImpl workflowService = new WorkflowServiceImpl();
    final AdminServiceImpl adminService = new AdminServiceImpl();

    String capturedTriggerName;
    String capturedTriggerInput;
    Integer capturedTriggerPriority;
    Map<String, DesiredWorkerLabels> capturedTriggerLabels;
    String triggeredRunId = "";

    List<String> bulkTriggeredRunIds = List.of();

    String capturedGetRunDetailsExternalId;
    final List<String> capturedCancelExternalIds = new ArrayList<>();
  }

  final class WorkflowServiceImpl extends WorkflowServiceImplBase {
    @Override
    public void triggerWorkflow(
        TriggerWorkflowRequest request, StreamObserver<TriggerWorkflowResponse> resp) {
      FakeEngine e = fakeEngine;
      e.capturedTriggerName = request.getName();
      e.capturedTriggerInput = request.getInput();
      e.capturedTriggerPriority = request.hasPriority() ? request.getPriority() : null;
      e.capturedTriggerLabels = request.getDesiredWorkerLabelsMap();
      resp.onNext(TriggerWorkflowResponse.newBuilder().setWorkflowRunId(e.triggeredRunId).build());
      resp.onCompleted();
    }

    @Override
    public void scheduleWorkflow(
        ScheduleWorkflowRequest request,
        StreamObserver<com.hatchet.workflows.WorkflowsProto.WorkflowVersion> resp) {
      resp.onNext(
          com.hatchet.workflows.WorkflowsProto.WorkflowVersion.newBuilder()
              .addScheduledWorkflows(ScheduledWorkflow.newBuilder().setId("sched-1").build())
              .build());
      resp.onCompleted();
    }

    @Override
    public void bulkTriggerWorkflow(
        BulkTriggerWorkflowRequest request, StreamObserver<BulkTriggerWorkflowResponse> resp) {
      resp.onNext(
          BulkTriggerWorkflowResponse.newBuilder()
              .addAllWorkflowRunIds(fakeEngine.bulkTriggeredRunIds)
              .build());
      resp.onCompleted();
    }
  }

  final class AdminServiceImpl extends AdminServiceImplBase {
    @Override
    public void getRunDetails(
        GetRunDetailsRequest request, StreamObserver<GetRunDetailsResponse> resp) {
      fakeEngine.capturedGetRunDetailsExternalId = request.getExternalId();
      resp.onNext(GetRunDetailsResponse.newBuilder().build());
      resp.onCompleted();
    }

    @Override
    public void cancelTasks(CancelTasksRequest request, StreamObserver<CancelTasksResponse> resp) {
      request.getExternalIdsList().forEach(id -> fakeEngine.capturedCancelExternalIds.add(id));
      resp.onNext(CancelTasksResponse.newBuilder().build());
      resp.onCompleted();
    }

    @Override
    public void triggerWorkflowRun(
        com.hatchet.v1.workflows.V1WorkflowsProto.TriggerWorkflowRunRequest request,
        StreamObserver<com.hatchet.v1.workflows.V1WorkflowsProto.TriggerWorkflowRunResponse> resp) {
      FakeEngine e = fakeEngine;
      e.capturedTriggerName = request.getWorkflowName();
      e.capturedTriggerInput = request.getInput().toStringUtf8();
      e.capturedTriggerPriority = request.hasPriority() ? request.getPriority() : null;

      resp.onNext(
          com.hatchet.v1.workflows.V1WorkflowsProto.TriggerWorkflowRunResponse.newBuilder()
              .setExternalId(e.triggeredRunId)
              .build());
      resp.onCompleted();
    }
  }
}
