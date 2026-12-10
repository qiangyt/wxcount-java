/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.dispatcher.DispatcherGrpc;
import com.hatchet.dispatcher.DispatcherProto;
import com.hatchet.events.EventsProto;
import com.hatchet.events.EventsServiceGrpc;
import com.hatchet.v1.dispatcher.V1DispatcherGrpc;
import com.hatchet.v1.dispatcher.V1DispatcherProto;
import com.hatchet.v1.shared.condition.ConditionProto;
import com.hatchet.v1.shared.trigger.TriggerProto;
import com.hatchet.v1.workflows.AdminServiceGrpc;
import com.hatchet.v1.workflows.V1WorkflowsProto;
import com.hatchet.workflows.WorkflowServiceGrpc;
import com.hatchet.workflows.WorkflowsProto;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HatchetStubsPresenceTest {

  @Test
  void dispatcherGrpcStub_shouldBeGenerated() {
    assertThat(DispatcherGrpc.class).isNotNull();
    assertThat(DispatcherGrpc.class.getPackageName()).isEqualTo("com.hatchet.dispatcher");
    assertThat(DispatcherProto.class).isNotNull();
  }

  @Test
  void eventsServiceGrpcStub_shouldBeGenerated() {
    assertThat(EventsServiceGrpc.class).isNotNull();
    assertThat(EventsServiceGrpc.class.getPackageName()).isEqualTo("com.hatchet.events");
    assertThat(EventsProto.class).isNotNull();
  }

  @Test
  void workflowServiceGrpcStub_shouldBeGenerated() {
    assertThat(WorkflowServiceGrpc.class).isNotNull();
    assertThat(WorkflowServiceGrpc.class.getPackageName()).isEqualTo("com.hatchet.workflows");
    assertThat(WorkflowsProto.class).isNotNull();
  }

  @Test
  void v1AdminServiceGrpcStub_shouldBeGenerated() {
    assertThat(AdminServiceGrpc.class).isNotNull();
    assertThat(AdminServiceGrpc.class.getPackageName()).isEqualTo("com.hatchet.v1.workflows");
    assertThat(V1WorkflowsProto.class).isNotNull();
  }

  @Test
  void v1DispatcherGrpcStub_shouldBeGenerated() {
    assertThat(V1DispatcherGrpc.class).isNotNull();
    assertThat(V1DispatcherGrpc.class.getPackageName()).isEqualTo("com.hatchet.v1.dispatcher");
    assertThat(V1DispatcherProto.class).isNotNull();
  }

  @Test
  void v1SharedProtos_shouldBeGenerated() {
    assertThat(ConditionProto.class).isNotNull();
    assertThat(ConditionProto.class.getPackageName()).isEqualTo("com.hatchet.v1.shared.condition");
    assertThat(TriggerProto.class).isNotNull();
    assertThat(TriggerProto.class.getPackageName()).isEqualTo("com.hatchet.v1.shared.trigger");
  }

  @Test
  void v1WorkflowsIdempotencyAdditions_shouldBeGenerated() {
    assertThat(V1WorkflowsProto.IdempotencyMethod.TTL.getNumber()).isZero();
    assertThat(V1WorkflowsProto.IdempotencyMethod.STATUS.getNumber()).isEqualTo(1);
    assertThat(V1WorkflowsProto.IdempotencyCollisionError.class).isNotNull();
    assertThat(V1WorkflowsProto.BulkTriggerIdempotencyCollisionError.class).isNotNull();

    V1WorkflowsProto.IdempotencyConfig idempotency =
        V1WorkflowsProto.IdempotencyConfig.newBuilder()
            .setExpression("input.user_id")
            .setTtlMs(60_000L)
            .setMethod(V1WorkflowsProto.IdempotencyMethod.STATUS)
            .build();
    V1WorkflowsProto.CreateWorkflowVersionRequest request =
        V1WorkflowsProto.CreateWorkflowVersionRequest.newBuilder()
            .setName("idempotency-workflow")
            .setIdempotency(idempotency)
            .build();
    assertThat(request.hasIdempotency()).isTrue();
    assertThat(request.getIdempotency().getExpression()).isEqualTo("input.user_id");
    assertThat(request.getIdempotency().getTtlMs()).isEqualTo(60_000L);
    assertThat(request.getIdempotency().getMethod())
        .isEqualTo(V1WorkflowsProto.IdempotencyMethod.STATUS);
  }

  @Test
  void v1WorkflowsBatchAndConcurrencyAdditions_shouldBeGenerated() {
    assertThat(V1WorkflowsProto.ConcurrencyLimitStrategy.CANCEL_QUEUED_EXCEPT_NEWEST.getNumber())
        .isEqualTo(5);
    assertThat(V1WorkflowsProto.ConcurrencyLimitStrategy.CANCEL_QUEUED_EXCEPT_OLDEST.getNumber())
        .isEqualTo(6);

    V1WorkflowsProto.TaskBatchConfig batch =
        V1WorkflowsProto.TaskBatchConfig.newBuilder()
            .setBatchMaxSize(64)
            .setBatchMaxIntervalMs(1_000)
            .setBatchGroupKey("tenant_id")
            .setBatchGroupMaxRuns(4)
            .setBroadcastOutput(true)
            .build();
    V1WorkflowsProto.CreateTaskOpts task =
        V1WorkflowsProto.CreateTaskOpts.newBuilder()
            .setReadableId("batch-step")
            .setAction("batch:action")
            .setBatch(batch)
            .build();
    assertThat(task.hasBatch()).isTrue();
    assertThat(task.getBatch().getBatchMaxSize()).isEqualTo(64);
    assertThat(task.getBatch().getBroadcastOutput()).isTrue();
  }

  @Test
  void v1DispatcherCompletedResponseFailureFields_shouldBeGenerated() {
    V1DispatcherProto.DurableTaskEventLogEntryCompletedResponse response =
        V1DispatcherProto.DurableTaskEventLogEntryCompletedResponse.newBuilder()
            .setIsFailure(true)
            .setErrorMessage("task failed")
            .build();
    assertThat(response.getIsFailure()).isTrue();
    assertThat(response.hasErrorMessage()).isTrue();
    assertThat(response.getErrorMessage()).isEqualTo("task failed");
  }
}
