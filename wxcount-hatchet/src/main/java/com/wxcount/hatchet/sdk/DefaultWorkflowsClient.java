/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;
import tools.jackson.core.type.TypeReference;

public final class DefaultWorkflowsClient implements WorkflowsClient {

  private static final TypeReference<List<WorkflowDto>> LIST_TYPE_REF = new TypeReference<>() {};

  private final HatchetRestTransport transport;

  public DefaultWorkflowsClient(HatchetRestTransport transport) {
    this.transport = transport;
  }

  @Override
  public List<WorkflowDto> list() {
    return transport.get("/api/v1/workflows", LIST_TYPE_REF);
  }

  @Override
  public WorkflowDto get(String workflowId) {
    return transport.get("/api/v1/workflows/" + workflowId, WorkflowDto.class);
  }
}
