/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public interface LogsClient {

  List<LogDto> list(String taskExternalId);

  List<LogDto> list(String taskExternalId, LogListOpts opts);
}
