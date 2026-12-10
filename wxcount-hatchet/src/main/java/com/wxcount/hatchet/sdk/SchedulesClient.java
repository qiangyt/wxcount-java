/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public interface SchedulesClient {

  ScheduleDto create(ScheduleCreateOpts opts);

  List<ScheduleDto> list();

  List<ScheduleDto> list(String workflowId);

  ScheduleDto get(String id);

  boolean delete(String id);
}
