/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public interface WorkersClient {

  List<WorkerDto> list();

  WorkerDto get(String workerId);
}
