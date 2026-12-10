/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import com.hatchet.v1.workflows.V1WorkflowsProto.RunStatus;

public enum HatchetRunStatus {
  QUEUED,
  RUNNING,
  COMPLETED,
  FAILED,
  CANCELLED,

  EVICTED;

  static HatchetRunStatus fromProto(RunStatus proto) {
    if (proto == null) {
      throw new HatchetStateException("proto RunStatus must not be null");
    }
    return switch (proto) {
      case QUEUED -> QUEUED;
      case RUNNING -> RUNNING;
      case COMPLETED -> COMPLETED;
      case FAILED -> FAILED;
      case CANCELLED -> CANCELLED;
      case EVICTED -> EVICTED;
      case UNRECOGNIZED ->
          throw new HatchetStateException(
              "unsupported proto RunStatus: UNRECOGNIZED (TODO: track SDK upgrade)");
    };
  }
}
