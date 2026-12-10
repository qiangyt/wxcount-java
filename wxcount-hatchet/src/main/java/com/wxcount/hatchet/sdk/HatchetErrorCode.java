/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.common.error.ErrorCodeRegistry;
import com.wxcount.common.error.StandardErrorCode;

public enum HatchetErrorCode implements StandardErrorCode {
  RPC_FAILED("HATCHET", 5001, "hatchet.rpc_failed", 502),
  MAPPING_FAILED("HATCHET", 5002, "hatchet.mapping_failed", 500),
  CRON_INVALID("HATCHET", 5003, "hatchet.cron_invalid", 400),
  ARGUMENT_INVALID("HATCHET", 5004, "hatchet.argument_invalid", 400),
  STATE_INVALID("HATCHET", 5005, "hatchet.state_invalid", 500),
  RESULT_NOT_READY("HATCHET", 5006, "hatchet.result_not_ready", 404),

  CYCLE_DETECTED("HATCHET", 5007, "hatchet.cycle_detected", 400),

  PARENT_OUTPUT_MISSING("HATCHET", 5008, "hatchet.parent_output_missing", 400),

  ON_FAILURE_STEP_NOT_FOUND("HATCHET", 5009, "hatchet.on_failure_step_not_found", 400),

  DUPLICATE_ACTION_ID("HATCHET", 5010, "hatchet.duplicate_action_id", 400),

  INVALID_READABLE_ID("HATCHET", 5011, "hatchet.invalid_readable_id", 400),

  CONDITION_GROUP_INVALID("HATCHET", 5012, "hatchet.condition_group_invalid", 400),

  CONDITION_ORPHANED("HATCHET", 5013, "hatchet.condition_orphaned", 400),

  NON_DETERMINISM("HATCHET", 5014, "hatchet.non_determinism", 400),

  EVICTION_POLICY_INVALID("HATCHET", 5015, "hatchet.eviction_policy_invalid", 400),

  RUN_EVICTED("HATCHET", 5016, "hatchet.run_evicted", 409);

  private final String modulePrefix;
  private final int sequence;
  private final String messageKey;
  private final int httpStatus;

  HatchetErrorCode(String modulePrefix, int sequence, String messageKey, int httpStatus) {
    this.modulePrefix = modulePrefix;
    this.sequence = sequence;
    this.messageKey = messageKey;
    this.httpStatus = httpStatus;
  }

  @Override
  public String modulePrefix() {
    return modulePrefix;
  }

  @Override
  public int sequence() {
    return sequence;
  }

  @Override
  public String messageKey() {
    return messageKey;
  }

  @Override
  public int httpStatus() {
    return httpStatus;
  }

  static {
    for (HatchetErrorCode c : values()) {
      ErrorCodeRegistry.register(c);
    }
  }
}
