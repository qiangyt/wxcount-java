/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public interface RunsClient {

  RunDto get(String runId);

  HatchetRunStatus getStatus(String runId);

  default RunDto subscribeToStream(String runId) {
    throw new HatchetStateException(
        "subscribeToStream requires gRPC streaming, not implemented yet");
  }

  RestoreTaskResult restore(String taskExternalId);

  BranchResult branchDurableTask(String taskExternalId, long nodeId, long branchId);

  List<RunDto> list(String workflowId, HatchetRunStatus status);
}
