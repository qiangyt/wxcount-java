/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.common.exception.BusinessException;

public final class NonDeterminismException extends BusinessException {

  private final String taskExternalId;
  private final int invocationCount;
  private final String diff;

  public NonDeterminismException(String taskExternalId, int invocationCount, String diff) {
    super(
        HatchetErrorCode.NON_DETERMINISM,
        "Non-determinism detected in task "
            + taskExternalId
            + " (invocationCount="
            + invocationCount
            + "): "
            + diff);
    this.taskExternalId = taskExternalId;
    this.invocationCount = invocationCount;
    this.diff = diff;
  }

  public String getTaskExternalId() {
    return taskExternalId;
  }

  public int getInvocationCount() {
    return invocationCount;
  }

  public String getDiff() {
    return diff;
  }
}
