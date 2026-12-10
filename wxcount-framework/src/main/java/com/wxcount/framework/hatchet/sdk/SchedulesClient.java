package com.wxcount.framework.hatchet.sdk;

import java.util.List;

public interface SchedulesClient {

  ScheduleDto create(ScheduleCreateOpts opts);

  List<ScheduleDto> list();

  List<ScheduleDto> list(String workflowId);

  ScheduleDto get(String id);

  boolean delete(String id);
}
