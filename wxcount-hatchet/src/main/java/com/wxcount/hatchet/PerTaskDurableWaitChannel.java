/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.DurableWaitChannel;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.WaitCondition;
import com.wxcount.hatchet.sdk.WaitResult;
import java.util.List;

final class PerTaskDurableWaitChannel implements DurableWaitChannel {

  private final DurableWaitChannel delegate;
  private final String taskRunExternalId;
  private final int invocationCount;

  PerTaskDurableWaitChannel(
      DurableWaitChannel delegate, String taskRunExternalId, int invocationCount) {
    if (delegate == null) {
      throw new HatchetArgumentException("delegate must not be null");
    }
    if (taskRunExternalId == null || taskRunExternalId.isBlank()) {
      throw new HatchetArgumentException("taskRunExternalId must not be null or blank");
    }
    if (invocationCount < 1) {
      throw new HatchetArgumentException("invocationCount must be >= 1 but got " + invocationCount);
    }
    this.delegate = delegate;
    this.taskRunExternalId = taskRunExternalId;
    this.invocationCount = invocationCount;
  }

  @Override
  public WaitResult waitFor(List<WaitCondition> conditions) {

    if (delegate instanceof V1DurableWaitChannel v1Channel) {
      return v1Channel.waitFor(taskRunExternalId, invocationCount, conditions);
    }

    return delegate.waitFor(conditions);
  }
}
