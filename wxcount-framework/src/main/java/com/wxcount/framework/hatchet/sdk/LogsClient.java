package com.wxcount.framework.hatchet.sdk;

import java.util.List;

public interface LogsClient {

  List<LogDto> list(String runId);

  List<LogDto> list(String runId, String action, String actor);
}
