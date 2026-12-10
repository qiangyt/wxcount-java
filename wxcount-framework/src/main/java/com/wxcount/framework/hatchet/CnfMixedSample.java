package com.wxcount.framework.hatchet;

import com.wxcount.framework.hatchet.sdk.HatchetArgumentException;
import com.wxcount.framework.hatchet.sdk.SkipIf;
import com.wxcount.framework.hatchet.sdk.SleepCondition;
import com.wxcount.framework.hatchet.sdk.Step;
import com.wxcount.framework.hatchet.sdk.StepContext;
import com.wxcount.framework.hatchet.sdk.UserEventCondition;
import com.wxcount.framework.hatchet.sdk.Workflow;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("devtools")
@Component
@Workflow(name = CnfMixedSample.WORKFLOW_NAME, version = "v1.0.0")
@Slf4j
public class CnfMixedSample {

  public static final String WORKFLOW_NAME = "sample-cnf-mixed";

  public static final String WORKFLOW_VERSION = "v1.0.0";

  public static final String PRODUCE_ACTION_ID = "sample-cnf-mixed:produce";

  public static final String GATED_ACTION_ID = "sample-cnf-mixed:gated";

  public static final String PRODUCE_READABLE_ID = "produce";

  public static final String GATED_READABLE_ID = "gated";

  public static final String SKIP_GROUP_ID = "g1";

  public static final String EVENT_GROUP_ID = "g2";

  public static final String SLEEP_GROUP_ID = "g3";

  public static final String EVENT_KEY = "or-group-cnf:mixed:go";

  public static final String SLEEP_DURATION = "30s";

  private static final Map<String, Boolean> PRODUCE_RAN = new ConcurrentHashMap<>();

  private static final Map<String, Boolean> GATED_RAN = new ConcurrentHashMap<>();

  public static Optional<MixedState> getResult(String runId) {
    if (runId == null || runId.isBlank()) {
      return Optional.empty();
    }
    if (!PRODUCE_RAN.containsKey(runId)) {
      return Optional.empty();
    }
    return Optional.of(
        new MixedState(
            Boolean.TRUE.equals(PRODUCE_RAN.get(runId)),
            Boolean.TRUE.equals(GATED_RAN.get(runId))));
  }

  public static void clearResult(String runId) {
    if (runId != null) {
      PRODUCE_RAN.remove(runId);
      GATED_RAN.remove(runId);
    }
  }

  @Step(actionId = PRODUCE_ACTION_ID, order = 1, readableId = PRODUCE_READABLE_ID)
  public Signal produce(StepContext ctx) {
    PRODUCE_RAN.put(ctx.runId(), Boolean.TRUE);
    MixedInput input = ctx.input(MixedInput.class);
    Signal signal = new Signal(input.abort());
    log.info(
        "cnf mixed produce done: actionId={} runId={} abort={}",
        ctx.actionId(),
        ctx.runId(),
        signal.abort());
    return signal;
  }

  @Step(
      actionId = GATED_ACTION_ID,
      order = 2,
      parents = {PRODUCE_READABLE_ID},
      readableId = GATED_READABLE_ID)
  @SkipIf(parent = PRODUCE_READABLE_ID, expr = "output.abort == true", orGroupId = SKIP_GROUP_ID)
  @UserEventCondition(eventKey = EVENT_KEY, orGroupId = EVENT_GROUP_ID)
  @SleepCondition(duration = SLEEP_DURATION, orGroupId = SLEEP_GROUP_ID)
  public GatedOutput gated(StepContext ctx) {
    GATED_RAN.put(ctx.runId(), Boolean.TRUE);
    GatedOutput output = new GatedOutput("gated-executed");
    log.info(
        "cnf mixed gated ran (skip group unsatisfied, queue groups satisfied): actionId={} runId={}",
        ctx.actionId(),
        ctx.runId());
    return output;
  }

  public record MixedInput(boolean abort) {

    public MixedInput {

    }
  }

  public record Signal(boolean abort) {

    public Signal {

    }
  }

  public record GatedOutput(String marker) {

    public GatedOutput {
      if (marker == null) {
        throw new HatchetArgumentException("marker must not be null");
      }
    }
  }

  public record MixedState(boolean produceRan, boolean gatedRan) {

    public MixedState {

    }
  }
}
