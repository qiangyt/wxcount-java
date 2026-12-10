/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public interface LogsClient {

  List<LogDto> list(String runId);

  List<LogDto> list(String runId, String action, String actor);
}
