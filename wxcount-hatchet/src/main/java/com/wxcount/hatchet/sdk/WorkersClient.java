/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public interface WorkersClient {

  List<WorkerDto> list();

  List<WorkerDto> list(String workflowId);

  WorkerDto get(String workerId);
}
