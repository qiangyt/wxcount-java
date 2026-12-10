package com.wxcount.framework.hatchet.sdk;

import java.util.List;

public interface WorkflowsClient {

  List<WorkflowDto> list();

  WorkflowDto get(String workflowId);
}
