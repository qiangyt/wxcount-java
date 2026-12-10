/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public interface RateLimitsClient {

  RateLimitDto upsert(RateLimitCreateOpts opts);

  List<RateLimitDto> list();

  List<RateLimitDto> list(String workflowId);
}
