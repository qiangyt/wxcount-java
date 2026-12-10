/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public interface WorkflowsClient {

  List<WorkflowDto> list();

  WorkflowDto get(String workflowId);

  boolean delete(String workflowId);
}
