/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.time.Instant;
import java.util.List;

public interface DurableWaitChannel {

  WaitResult waitFor(List<WaitCondition> conditions);
}
