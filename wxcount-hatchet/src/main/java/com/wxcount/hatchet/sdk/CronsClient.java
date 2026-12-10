/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public interface CronsClient {

  CronDto create(String workflowName, CronCreateOpts opts);

  List<CronDto> list();

  CronDto get(String id);

  boolean delete(String id);
}
