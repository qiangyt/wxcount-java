/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.google.protobuf.ByteString;
import com.google.protobuf.Timestamp;
import com.hatchet.v1.workflows.AdminServiceGrpc.AdminServiceBlockingV2Stub;
import com.hatchet.v1.workflows.V1WorkflowsProto.TriggerWorkflowRunRequest;
import com.hatchet.v1.workflows.V1WorkflowsProto.TriggerWorkflowRunResponse;
import com.hatchet.workflows.WorkflowServiceGrpc.WorkflowServiceBlockingV2Stub;
import com.hatchet.workflows.WorkflowsProto.ScheduleWorkflowRequest;
import com.hatchet.workflows.WorkflowsProto.ScheduledWorkflow;
import com.hatchet.workflows.WorkflowsProto.WorkflowVersion;
import io.grpc.StatusException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class TriggerBuilder {

  private final WorkflowServiceBlockingV2Stub workflowStub;
  private final AdminServiceBlockingV2Stub adminStub;
  private final PojoStructMapper mapper;
  private final TraceContextPropagator traceContextPropagator;
  private final String workflowName;
  private String inputJson = "";
  private Integer priority;
  private Map<String, String> desiredLabels;

  TriggerBuilder(
      WorkflowServiceBlockingV2Stub workflowStub,
      AdminServiceBlockingV2Stub adminStub,
      PojoStructMapper mapper,
      TraceContextPropagator traceContextPropagator,
      String workflowName) {
    this.workflowStub = workflowStub;
    this.adminStub = adminStub;
    this.mapper = mapper;
    this.traceContextPropagator = traceContextPropagator;
    this.workflowName = workflowName;
  }

  public TriggerBuilder withInput(Object pojo) {
    if (pojo == null) {
      return this;
    }
    this.inputJson = mapper.toJson(pojo);
    return this;
  }

  public TriggerBuilder withRunPriority(int priority) {
    if (priority <= 0) {
      throw new HatchetArgumentException("priority must be positive but got " + priority);
    }
    this.priority = priority;
    return this;
  }

  public TriggerBuilder withDesiredWorkerLabels(Map<String, String> labels) {
    if (labels == null) {
      throw new HatchetArgumentException("labels must not be null");
    }
    this.desiredLabels = labels;
    return this;
  }

  public String run() {

    TriggerWorkflowRunRequest.Builder builder =
        TriggerWorkflowRunRequest.newBuilder()
            .setWorkflowName(workflowName)
            .setInput(ByteString.copyFromUtf8(inputJson));
    if (priority != null) {
      builder.setPriority(priority);
    }

    Map<String, String> traceparent = traceContextPropagator.inject();
    if (traceparent.isEmpty()) {
      if (log.isDebugEnabled()) {
        log.debug(
            "[trigger] no active span, skipping traceparent injection, workflow={}", workflowName);
      }
    } else {
      String serialized = TraceContextPropagator.serializeAdditionalMetadata(traceparent);
      builder.setAdditionalMetadata(ByteString.copyFromUtf8(serialized));
      if (log.isDebugEnabled()) {
        log.debug(
            "[trigger] injected traceparent into additionalMetadata, workflow={}, size={}",
            workflowName,
            serialized.length());
      }
    }
    TriggerWorkflowRunRequest request = builder.build();
    TriggerWorkflowRunResponse response;
    try {
      response = adminStub.triggerWorkflowRun(request);
    } catch (StatusException e) {
      throw new HatchetRpcException(
          "triggerWorkflowRun (V1) RPC failed for '" + workflowName + "'", e);
    }

    String runId = response.getExternalId();
    log.info("[trigger] V1 triggerWorkflowRun ok, workflow={}, externalId={}", workflowName, runId);
    if (runId == null || runId.isEmpty()) {
      throw new HatchetStateException(
          "triggerWorkflowRun returned empty externalId for workflow '" + workflowName + "'");
    }
    return runId;
  }

  public String scheduleAt(Instant triggerAt) {
    if (triggerAt == null) {
      throw new HatchetArgumentException("triggerAt must not be null");
    }
    Timestamp ts =
        Timestamp.newBuilder()
            .setSeconds(triggerAt.getEpochSecond())
            .setNanos(triggerAt.getNano())
            .build();
    ScheduleWorkflowRequest request =
        ScheduleWorkflowRequest.newBuilder()
            .setName(workflowName)
            .setInput(inputJson)
            .addSchedules(ts)
            .build();
    WorkflowVersion response;
    try {
      response = workflowStub.scheduleWorkflow(request);
    } catch (StatusException e) {
      throw new HatchetRpcException("scheduleWorkflow RPC failed for '" + workflowName + "'", e);
    }
    List<ScheduledWorkflow> scheduled = response.getScheduledWorkflowsList();
    if (scheduled.isEmpty()) {
      throw new HatchetStateException(
          "scheduleWorkflow returned no scheduled workflows for workflow '" + workflowName + "'");
    }
    return scheduled.get(0).getId();
  }
}
