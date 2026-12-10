/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public interface WorkflowsClient {

  List<WorkflowDto> list();

  WorkflowDto get(String workflowId);

  boolean delete(String workflowId);
}
