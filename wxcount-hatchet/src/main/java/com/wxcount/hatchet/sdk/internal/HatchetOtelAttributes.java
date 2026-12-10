/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

public final class HatchetOtelAttributes {

  public static final String WORKER_ID = "hatchet.worker_id";

  public static final String WORKFLOW_RUN_ID = "hatchet.workflow_run_id";

  public static final String STEP_RUN_ID = "hatchet.step_run_id";

  public static final String ACTION_ID = "hatchet.action_id";

  public static final String JOB_ID = "hatchet.job_id";

  public static final String JOB_RUN_ID = "hatchet.job_run_id";

  public static final String TASK_ID = "hatchet.task_id";

  public static final String TASK_RUN_EXTERNAL_ID = "hatchet.task_run_external_id";

  private HatchetOtelAttributes() {

  }
}
