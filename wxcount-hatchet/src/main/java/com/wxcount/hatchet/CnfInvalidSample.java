/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.CancelIf;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.SkipIf;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.Workflow;

@Workflow(name = "sample-cnf-invalid", version = "v1.0.0")
public class CnfInvalidSample {

  public static final String WORKFLOW_NAME = "sample-cnf-invalid";

  public static final String WORKFLOW_VERSION = "v1.0.0";

  public static final String STEP_A_ACTION_ID = "sample-cnf-invalid:stepA";

  public static final String STEP_B_ACTION_ID = "sample-cnf-invalid:stepB";

  public static final String GATED_ACTION_ID = "sample-cnf-invalid:gated";

  public static final String STEP_A_READABLE_ID = "stepA";

  public static final String STEP_B_READABLE_ID = "stepB";

  public static final String GATED_READABLE_ID = "gated";

  public static final String OR_GROUP_ID = "g1";

  @Step(actionId = STEP_A_ACTION_ID, order = 1, readableId = STEP_A_READABLE_ID)
  public StepAOutput stepA(StepContext ctx) {
    return new StepAOutput(true);
  }

  @Step(actionId = STEP_B_ACTION_ID, order = 2, readableId = STEP_B_READABLE_ID)
  public StepBOutput stepB(StepContext ctx) {
    return new StepBOutput(true);
  }

  @Step(
      actionId = GATED_ACTION_ID,
      order = 3,
      parents = {STEP_A_READABLE_ID, STEP_B_READABLE_ID},
      readableId = GATED_READABLE_ID)
  @SkipIf(parent = STEP_A_READABLE_ID, expr = "output.x == true", orGroupId = OR_GROUP_ID)
  @CancelIf(parent = STEP_B_READABLE_ID, expr = "output.y == true", orGroupId = OR_GROUP_ID)
  public GatedOutput gated(StepContext ctx) {
    return new GatedOutput("gated-executed");
  }

  public record StepAOutput(boolean x) {

    public StepAOutput {

    }
  }

  public record StepBOutput(boolean y) {

    public StepBOutput {

    }
  }

  public record GatedOutput(String marker) {

    public GatedOutput {
      if (marker == null) {
        throw new HatchetArgumentException("marker must not be null");
      }
    }
  }
}
