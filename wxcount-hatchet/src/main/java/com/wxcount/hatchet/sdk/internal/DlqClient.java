/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.hatchet.v1.workflows.AdminServiceGrpc.AdminServiceBlockingStub;
import com.hatchet.v1.workflows.V1WorkflowsProto.ReplayTasksRequest;
import com.hatchet.v1.workflows.V1WorkflowsProto.ReplayTasksResponse;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;

public final class DlqClient {

  private final AdminServiceBlockingStub adminStub;

  public DlqClient(AdminServiceBlockingStub adminStub) {
    if (adminStub == null) {
      throw new HatchetArgumentException("adminStub must not be null");
    }
    this.adminStub = adminStub;
  }

  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  public int replay(String externalTaskId) {
    if (externalTaskId == null || externalTaskId.isBlank()) {
      throw new HatchetArgumentException("externalTaskId must not be null or blank");
    }
    ReplayTasksRequest request =
        ReplayTasksRequest.newBuilder().addExternalIds(externalTaskId).build();
    try {
      ReplayTasksResponse response = adminStub.replayTasks(request);
      return response.getReplayedTasksCount();
    } catch (RuntimeException e) {
      throw new HatchetRpcException("replay task '" + externalTaskId + "' failed", e);
    }
  }
}
