package com.wxcount.framework.hatchet.sdk;

import java.util.List;

public interface WorkersClient {

  List<WorkerDto> list();

  List<WorkerDto> list(String workflowId);

  WorkerDto get(String workerId);
}
