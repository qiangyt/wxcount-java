/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public interface SchedulesClient {

  ScheduleDto create(String workflowName, ScheduleCreateOpts opts);

  List<ScheduleDto> list();

  List<ScheduleDto> list(String workflowId);

  ScheduleDto get(String id);

  ScheduleDto update(String id, String triggerAt);

  boolean delete(String id);

  ScheduleBulkDeleteResult bulkDelete(List<String> scheduledRunIds);
}
