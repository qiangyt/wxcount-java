/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.NonDeterminismException;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class NonDeterminismDetector {

  private final List<DurableCallRecord> firstExecutionRecords = new ArrayList<>();
  private boolean recording = true;

  public void startRecording() {
    recording = true;
    firstExecutionRecords.clear();
  }

  public void record(String callType, String keyArgs) {
    if (recording) {
      firstExecutionRecords.add(new DurableCallRecord(callType, keyArgs));
    }
  }

  public void verify(
      String taskExternalId, int invocationCount, List<DurableCallRecord> currentRecords) {
    recording = false;

    if (invocationCount <= 1) {
      return;
    }

    if (!firstExecutionRecords.equals(currentRecords)) {
      String diff = computeDiff(firstExecutionRecords, currentRecords);
      log.error(
          "Non-determinism detected in task {} (invocationCount={}): {}",
          taskExternalId,
          invocationCount,
          diff);
      throw new NonDeterminismException(taskExternalId, invocationCount, diff);
    }
  }

  @SuppressWarnings(
      "PMD.AppendCharacterWithChar")
  private String computeDiff(List<DurableCallRecord> expected, List<DurableCallRecord> actual) {
    StringBuilder sb = new StringBuilder();
    int maxLen = Math.max(expected.size(), actual.size());
    for (int i = 0; i < maxLen; i++) {
      if (i >= expected.size()) {
        sb.append("+").append(actual.get(i)).append("\n");
      } else if (i >= actual.size()) {
        sb.append("-").append(expected.get(i)).append("\n");
      } else if (!expected.get(i).equals(actual.get(i))) {
        sb.append("~").append(expected.get(i)).append(" -> ").append(actual.get(i)).append("\n");
      }
    }
    return sb.toString();
  }

  record DurableCallRecord(String type, String keyArgs) {}
}
