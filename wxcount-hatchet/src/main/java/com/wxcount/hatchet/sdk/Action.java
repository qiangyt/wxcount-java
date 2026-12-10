/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.hatchet.dispatcher.DispatcherProto.AssignedAction;

public record Action(
    String actionId,
    String workflowRunId,
    String taskRunExternalId,
    String actionPayload,
    int durableTaskInvocationCount) {

  public Action(
      String actionId, String workflowRunId, String taskRunExternalId, String actionPayload) {
    this(actionId, workflowRunId, taskRunExternalId, actionPayload, 0);
  }

  @SuppressWarnings("PMD.CyclomaticComplexity")
  public static Action fromAssigned(AssignedAction assigned) {
    if (assigned == null) {
      throw new HatchetArgumentException("assigned must not be null");
    }
    String actionId = assigned.getActionId();
    if (actionId == null || actionId.isBlank()) {
      throw new HatchetArgumentException("action.actionId must not be null or blank");
    }
    String workflowRunId = assigned.getWorkflowRunId();
    if (workflowRunId == null || workflowRunId.isBlank()) {
      throw new HatchetArgumentException(
          "action.workflowRunId must not be null or blank (actionId=" + actionId + ")");
    }
    String taskRunExternalId = assigned.getTaskRunExternalId();
    if (taskRunExternalId == null || taskRunExternalId.isBlank()) {
      throw new HatchetArgumentException(
          "action.taskRunExternalId must not be null or blank (actionId=" + actionId + ")");
    }

    int invocationCount =
        assigned.hasDurableTaskInvocationCount() ? assigned.getDurableTaskInvocationCount() : 0;
    return new Action(
        actionId, workflowRunId, taskRunExternalId, assigned.getActionPayload(), invocationCount);
  }
}
