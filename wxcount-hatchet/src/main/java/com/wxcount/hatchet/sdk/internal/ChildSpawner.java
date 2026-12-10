/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.hatchet.v1.shared.trigger.TriggerProto.TriggerWorkflowRequest;
import com.hatchet.v1.workflows.V1WorkflowsProto.GetRunDetailsRequest;
import com.hatchet.v1.workflows.V1WorkflowsProto.GetRunDetailsResponse;
import com.hatchet.v1.workflows.V1WorkflowsProto.RunStatus;
import com.hatchet.v1.workflows.V1WorkflowsProto.TaskRunDetail;
import com.hatchet.workflows.WorkflowServiceGrpc.WorkflowServiceBlockingV2Stub;
import com.hatchet.workflows.WorkflowsProto.BulkTriggerWorkflowRequest;
import com.hatchet.workflows.WorkflowsProto.BulkTriggerWorkflowResponse;
import com.hatchet.workflows.WorkflowsProto.TriggerWorkflowResponse;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetChildAggregateException;
import com.wxcount.hatchet.sdk.HatchetMappingException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.PojoStructMapper;
import com.wxcount.hatchet.sdk.TraceContextPropagator;
import com.wxcount.hatchet.sdk.WorkflowBuilder;
import com.wxcount.hatchet.sdk.WorkflowDefinition;
import io.grpc.StatusException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;

@SuppressWarnings({
  "PMD.CouplingBetweenObjects",
  "PMD.GodClass",
  "PMD.CyclomaticComplexity",
  "PMD.AvoidCatchingGenericException",
  "PMD.DoNotUseThreads",
  "PMD.PreserveStackTrace"
})
@Slf4j
public class ChildSpawner {

  private final WorkflowServiceBlockingV2Stub workflowStub;
  private final com.hatchet.v1.workflows.AdminServiceGrpc.AdminServiceBlockingV2Stub adminStub;
  private final PojoStructMapper mapper;
  private final long pollIntervalMs;
  private final long maxPollMillis;
  private final TraceContextPropagator traceContextPropagator;

  public ChildSpawner(
      WorkflowServiceBlockingV2Stub workflowStub,
      com.hatchet.v1.workflows.AdminServiceGrpc.AdminServiceBlockingV2Stub adminStub,
      PojoStructMapper mapper,
      long pollIntervalMs) {
    this(workflowStub, adminStub, mapper, pollIntervalMs, 0L, TraceContextPropagator.noOp());
  }

  public ChildSpawner(
      WorkflowServiceBlockingV2Stub workflowStub,
      com.hatchet.v1.workflows.AdminServiceGrpc.AdminServiceBlockingV2Stub adminStub,
      PojoStructMapper mapper,
      long pollIntervalMs,
      long maxPollMillis) {
    this(
        workflowStub,
        adminStub,
        mapper,
        pollIntervalMs,
        maxPollMillis,
        TraceContextPropagator.noOp());
  }

  public ChildSpawner(
      WorkflowServiceBlockingV2Stub workflowStub,
      com.hatchet.v1.workflows.AdminServiceGrpc.AdminServiceBlockingV2Stub adminStub,
      PojoStructMapper mapper,
      long pollIntervalMs,
      long maxPollMillis,
      TraceContextPropagator traceContextPropagator) {
    if (workflowStub == null) {
      throw new HatchetArgumentException("workflowStub must not be null");
    }
    if (adminStub == null) {
      throw new HatchetArgumentException("adminStub must not be null");
    }
    if (mapper == null) {
      throw new HatchetArgumentException("mapper must not be null");
    }
    if (pollIntervalMs <= 0) {
      throw new HatchetArgumentException(
          "pollIntervalMs must be positive but got " + pollIntervalMs);
    }
    if (traceContextPropagator == null) {
      throw new HatchetArgumentException("traceContextPropagator must not be null");
    }
    this.workflowStub = workflowStub;
    this.adminStub = adminStub;
    this.mapper = mapper;
    this.pollIntervalMs = pollIntervalMs;
    this.maxPollMillis = maxPollMillis;
    this.traceContextPropagator = traceContextPropagator;
  }

  protected ChildSpawner() {
    this.workflowStub = null;
    this.adminStub = null;
    this.mapper = null;
    this.pollIntervalMs = 0;
    this.maxPollMillis = 0;
    this.traceContextPropagator = TraceContextPropagator.noOp();
  }

  public <I, O> O spawnChild(
      Class<?> childWorkflowClass,
      I input,
      Class<O> outputClass,
      String parentWorkflowRunId,
      String parentTaskRunExternalId,
      int spawnSequence) {
    validateSpawnArgs(
        childWorkflowClass, input, outputClass, parentWorkflowRunId, parentTaskRunExternalId);

    String workflowName = resolveWorkflowName(childWorkflowClass);
    String inputJson = mapper.toJson(input);
    String childKey =
        UUID.nameUUIDFromBytes(
                (parentTaskRunExternalId + ":" + spawnSequence).getBytes(StandardCharsets.UTF_8))
            .toString();

    Map<String, String> traceparent = traceContextPropagator.inject();
    TriggerWorkflowRequest.Builder requestBuilder =
        TriggerWorkflowRequest.newBuilder()
            .setName(workflowName)
            .setInput(inputJson)
            .setParentId(parentWorkflowRunId)
            .setParentTaskRunExternalId(parentTaskRunExternalId)
            .setChildIndex(spawnSequence)
            .setChildKey(childKey);
    if (traceparent.isEmpty()) {
      if (log.isDebugEnabled()) {
        log.debug(
            "[child-spawn] no active span, skipping traceparent injection, parentTask={}, child={}",
            parentTaskRunExternalId,
            workflowName);
      }
    } else {
      requestBuilder.setAdditionalMetadata(
          TraceContextPropagator.serializeAdditionalMetadata(traceparent));
      if (log.isDebugEnabled()) {
        log.debug(
            "[child-spawn] injected traceparent into additionalMetadata, parentTask={}, child={}",
            parentTaskRunExternalId,
            workflowName);
      }
    }
    TriggerWorkflowRequest request = requestBuilder.build();

    TriggerWorkflowResponse response;
    try {
      response = workflowStub.triggerWorkflow(request);
    } catch (StatusException e) {
      throw new HatchetRpcException(
          "triggerWorkflow RPC failed for child workflow=" + workflowName, e);
    }
    String childRunId = response.getWorkflowRunId();
    if (childRunId == null || childRunId.isEmpty()) {
      throw new HatchetStateException(
          "triggerWorkflow returned empty runId for child workflow '" + workflowName + "'");
    }

    return waitForChildAndExtract(childRunId, outputClass, workflowName);
  }

  public <I, O> List<O> runMany(
      Class<?> childWorkflowClass,
      List<I> inputs,
      Class<O> outputClass,
      String parentWorkflowRunId,
      String parentTaskRunExternalId) {
    validateRunManyArgs(
        childWorkflowClass, inputs, outputClass, parentWorkflowRunId, parentTaskRunExternalId);

    if (inputs.isEmpty()) {
      return List.of();
    }

    String workflowName = resolveWorkflowName(childWorkflowClass);
    List<TriggerWorkflowRequest> requests = new ArrayList<>(inputs.size());
    for (int i = 0; i < inputs.size(); i++) {
      String inputJson = mapper.toJson(inputs.get(i));
      requests.add(
          TriggerWorkflowRequest.newBuilder()
              .setName(workflowName)
              .setInput(inputJson)
              .setParentId(parentWorkflowRunId)
              .setParentTaskRunExternalId(parentTaskRunExternalId)
              .setChildIndex(i)
              .build());
    }

    BulkTriggerWorkflowRequest bulkRequest =
        BulkTriggerWorkflowRequest.newBuilder().addAllWorkflows(requests).build();
    BulkTriggerWorkflowResponse response;
    try {
      response = workflowStub.bulkTriggerWorkflow(bulkRequest);
    } catch (StatusException e) {
      throw new HatchetRpcException(
          "bulkTriggerWorkflow RPC failed for child workflow=" + workflowName, e);
    }
    List<String> childRunIds = response.getWorkflowRunIdsList();
    if (childRunIds.size() != inputs.size()) {
      throw new HatchetStateException(
          "bulkTriggerWorkflow returned "
              + childRunIds.size()
              + " runIds but requested "
              + inputs.size()
              + " for workflow='"
              + workflowName
              + "'");
    }

    List<O> successes = new ArrayList<>();
    List<HatchetChildAggregateException.ChildFailure> failures = new ArrayList<>();
    for (int i = 0; i < childRunIds.size(); i++) {
      String childRunId = childRunIds.get(i);
      try {
        O result = waitForChildAndExtract(childRunId, outputClass, workflowName);
        successes.add(result);
      } catch (RuntimeException e) {
        failures.add(
            new HatchetChildAggregateException.ChildFailure(i, childRunId, e.getMessage(), e));
      }
    }

    if (!failures.isEmpty()) {
      throw new HatchetChildAggregateException(
          "runMany partial failure: "
              + failures.size()
              + " of "
              + inputs.size()
              + " children failed",
          successes,
          failures);
    }

    return successes;
  }

  private String resolveWorkflowName(Class<?> workflowClass) {
    WorkflowDefinition def = WorkflowBuilder.from(workflowClass);
    return def.name();
  }

  private <O> O waitForChildAndExtract(
      String childRunId, Class<O> outputClass, String workflowName) {
    GetRunDetailsResponse details = pollUntilDone(childRunId, workflowName);

    if (details.getIsEvicted()) {
      throw new HatchetStateException(
          "child workflow run '" + childRunId + "' (workflow='" + workflowName + "') was evicted");
    }

    if (details.getStatus() == RunStatus.FAILED) {
      String error = extractErrorFromTaskRuns(details.getTaskRunsMap());
      throw new HatchetStateException(
          "child workflow run '"
              + childRunId
              + "' (workflow='"
              + workflowName
              + "') failed: "
              + (error != null ? error : "no error detail"));
    }

    Map<String, TaskRunDetail> taskRuns = details.getTaskRunsMap();
    if (taskRuns.size() != 1) {
      throw new HatchetStateException(
          "child workflow run '"
              + childRunId
              + "' (workflow='"
              + workflowName
              + "') has "
              + taskRuns.size()
              + " task runs; multi-task child result aggregation is not supported in this version; "
              + "use a single-task workflow or wait for future extension");
    }

    TaskRunDetail taskRun = taskRuns.values().iterator().next();

    if (taskRun.getIsEvicted()) {
      throw new HatchetStateException(
          "child workflow task run '"
              + taskRun.getExternalId()
              + "' (workflow='"
              + workflowName
              + "') was evicted");
    }
    if (taskRun.getStatus() == RunStatus.FAILED) {
      String error = taskRun.hasError() ? taskRun.getError() : null;
      throw new HatchetStateException(
          "child workflow task run '"
              + taskRun.getExternalId()
              + "' (workflow='"
              + workflowName
              + "') failed: "
              + (error != null ? error : "no error detail"));
    }

    if (!taskRun.hasOutput()) {
      return null;
    }
    String outputJson = taskRun.getOutput().toStringUtf8();
    return mapper.fromJson(outputJson, outputClass);
  }

  private static final long MAX_POLL_BACKOFF_MS = 5000L;

  private GetRunDetailsResponse pollUntilDone(String childRunId, String workflowName) {
    long startTime = System.currentTimeMillis();
    long currentIntervalMs = pollIntervalMs;
    while (true) {
      GetRunDetailsRequest request =
          GetRunDetailsRequest.newBuilder().setExternalId(childRunId).build();
      GetRunDetailsResponse response;
      try {
        response = adminStub.getRunDetails(request);
      } catch (StatusException e) {
        throw new HatchetRpcException("getRunDetails RPC failed for childRunId=" + childRunId, e);
      }
      if (response.getDone()) {
        return response;
      }
      if (maxPollMillis > 0 && System.currentTimeMillis() - startTime >= maxPollMillis) {
        throw new HatchetStateException(
            "child workflow run '"
                + childRunId
                + "' (workflow='"
                + workflowName
                + "') did not complete within maxPollMillis="
                + maxPollMillis);
      }
      try {
        sleepForTest(currentIntervalMs);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new HatchetStateException(
            "interrupted while waiting for child workflow run '"
                + childRunId
                + "' (workflow='"
                + workflowName
                + "')");
      }

      currentIntervalMs = Math.min(currentIntervalMs * 2, MAX_POLL_BACKOFF_MS);
    }
  }

  protected void sleepForTest(long millis) throws InterruptedException {
    Thread.sleep(millis);
  }

  private String extractErrorFromTaskRuns(Map<String, TaskRunDetail> taskRuns) {
    for (TaskRunDetail tr : taskRuns.values()) {
      if (tr.hasError()) {
        return tr.getError();
      }
    }
    return null;
  }

  private void validateSpawnArgs(
      Class<?> childWorkflowClass,
      Object input,
      Class<?> outputClass,
      String parentWorkflowRunId,
      String parentTaskRunExternalId) {
    if (childWorkflowClass == null) {
      throw new HatchetArgumentException("childWorkflowClass must not be null");
    }
    if (input == null) {
      throw new HatchetArgumentException("input must not be null");
    }
    if (outputClass == null) {
      throw new HatchetArgumentException("outputClass must not be null");
    }
    if (parentWorkflowRunId == null) {
      throw new HatchetArgumentException("parentWorkflowRunId must not be null");
    }
    if (parentTaskRunExternalId == null) {
      throw new HatchetArgumentException("parentTaskRunExternalId must not be null");
    }
  }

  private void validateRunManyArgs(
      Class<?> childWorkflowClass,
      List<?> inputs,
      Class<?> outputClass,
      String parentWorkflowRunId,
      String parentTaskRunExternalId) {
    if (childWorkflowClass == null) {
      throw new HatchetArgumentException("childWorkflowClass must not be null");
    }
    if (inputs == null) {
      throw new HatchetArgumentException("inputs must not be null");
    }
    if (outputClass == null) {
      throw new HatchetArgumentException("outputClass must not be null");
    }
    if (parentWorkflowRunId == null) {
      throw new HatchetArgumentException("parentWorkflowRunId must not be null");
    }
    if (parentTaskRunExternalId == null) {
      throw new HatchetArgumentException("parentTaskRunExternalId must not be null");
    }
  }
}
