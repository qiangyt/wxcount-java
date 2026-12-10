package com.wxcount.framework.hatchet;

import com.wxcount.framework.hatchet.sdk.Step;
import com.wxcount.framework.hatchet.sdk.StepContext;
import com.wxcount.framework.hatchet.sdk.Workflow;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("devtools")
@Component
@Workflow(name = NoOpWorkflowSample.WORKFLOW_NAME, version = "v1.0.0")
public class NoOpWorkflowSample {

  public static final String WORKFLOW_NAME = "sample-no-op-workflow";

  public static final String ACTION_ID = "sample:no-op";

  public static final String STEP_READABLE_ID = "no-op";

  @Step(actionId = ACTION_ID, order = 1, readableId = STEP_READABLE_ID)
  public void handle(StepContext ctx) {

  }
}
