/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.hatchet.sdk.internal.ConditionsValidator;
import com.wxcount.hatchet.sdk.internal.CronValidator;
import com.wxcount.hatchet.sdk.internal.DagCycleDetector;
import com.wxcount.hatchet.sdk.internal.DurableSideEffectFinding;
import com.wxcount.hatchet.sdk.internal.DurableSideEffectLint;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@SuppressWarnings(
    "PMD.CouplingBetweenObjects")

public final class WorkflowBuilder {

  private WorkflowBuilder() {}

  @SuppressWarnings({"PMD.CyclomaticComplexity", "PMD.CognitiveComplexity", "PMD.NPathComplexity"})
  public static WorkflowDefinition from(Class<?> workflowClass) {
    if (workflowClass == null) {
      throw new HatchetArgumentException("workflowClass must not be null");
    }
    Workflow workflow = workflowClass.getAnnotation(Workflow.class);
    if (workflow == null) {
      throw new HatchetArgumentException(
          "Class " + workflowClass.getName() + " must be annotated with @Workflow");
    }

    CronValidator.validate(workflow.cron());

    WorkflowPolicy workflowPolicy =
        new WorkflowPolicy(
            workflowClass.getAnnotation(RetryPolicy.class),
            workflowClass.getAnnotation(Timeout.class),
            workflowClass.getAnnotation(Priority.class),
            workflowClass.getAnnotation(Concurrency.class));

    List<StepDefinition> steps = new ArrayList<>();
    for (Method method : workflowClass.getDeclaredMethods()) {
      Step step = method.getAnnotation(Step.class);
      if (step != null) {
        StepPolicy stepPolicy =
            new StepPolicy(
                method.getAnnotation(RetryPolicy.class),
                method.getAnnotation(Timeout.class),
                method.getAnnotation(RateLimit.class),
                method.getAnnotation(Concurrency.class));
        List<MatchCondition> conditions = parseConditions(method);
        steps.add(
            new StepDefinition(
                step.actionId(),
                step.order(),
                stepPolicy,
                Arrays.asList(step.parents()),
                step.readableId(),
                false,
                conditions));
      }
      DurableTask durableTask = method.getAnnotation(DurableTask.class);
      if (durableTask != null) {
        StepPolicy stepPolicy =
            new StepPolicy(
                method.getAnnotation(RetryPolicy.class),
                method.getAnnotation(Timeout.class),
                method.getAnnotation(RateLimit.class),
                method.getAnnotation(Concurrency.class));
        List<MatchCondition> conditions = parseConditions(method);
        steps.add(
            new StepDefinition(
                durableTask.actionId(),
                1,
                stepPolicy,
                Arrays.asList(durableTask.parents()),
                durableTask.readableId(),
                true,
                conditions));
      }
    }
    steps.sort(
        Comparator.comparingInt(StepDefinition::order).thenComparing(StepDefinition::actionId));

    validateParentReferences(workflow.name(), steps);
    validateConditions(workflow.name(), steps);
    String cycle = DagCycleDetector.detectCycle(steps);
    if (cycle != null) {
      throw new HatchetStateException(HatchetErrorCode.CYCLE_DETECTED, "cycle detected: " + cycle);
    }

    boolean hasDurable = steps.stream().anyMatch(StepDefinition::durable);
    boolean hasParents = steps.stream().anyMatch(s -> !s.parents().isEmpty());
    int stepCount = steps.size();
    String kind;
    if (hasDurable) {
      kind = "DURABLE";
    } else {
      kind = (hasParents || stepCount >= 2) ? "DAG" : "FUNCTION";
    }
    if (stepCount == 1 && hasParents && !hasDurable) {
      log.warn(
          "Workflow '{}' has only 1 step but declares parents — this is an invalid configuration; "
              + "setting kind='DAG' anyway",
          workflow.name());
    }

    validateOnFailureStep(workflow.name(), workflow.onFailureStep(), steps);

    if (hasDurable) {
      List<DurableSideEffectFinding> findings = DurableSideEffectLint.lint(workflowClass);
      for (DurableSideEffectFinding finding : findings) {
        log.warn(
            "Workflow '{}' durable step '{}' may contain external side effect: {}. "
                + "Durable task methods should only call DurableContext APIs (sleepFor / waitForEvent / runMany) "
                + "to preserve exactly-once semantics. Please review manually.",
            workflow.name(),
            finding.actionId(),
            finding.reference());
      }
    }

    return new WorkflowDefinition(
        workflow.name(),
        workflow.version(),
        workflow.cron(),
        Arrays.asList(workflow.events()),
        steps,
        workflowPolicy,
        kind,
        workflow.onFailureStep(),
        resolveStickyStrategy(workflowClass),
        resolveIdempotencyKey(workflowClass),
        resolveDefaultFilters(workflowClass),
        resolveEvictionPolicy(workflow));
  }

  private static String resolveStickyStrategy(Class<?> workflowClass) {
    StickyStrategy sticky = workflowClass.getAnnotation(StickyStrategy.class);
    return sticky != null ? sticky.value() : "";
  }

  private static String resolveIdempotencyKey(Class<?> workflowClass) {
    Idempotency idempotency = workflowClass.getAnnotation(Idempotency.class);
    return idempotency != null ? idempotency.key() : "";
  }

  private static List<DefaultFilters> resolveDefaultFilters(Class<?> workflowClass) {
    DefaultFilters[] filters = workflowClass.getAnnotationsByType(DefaultFilters.class);
    return filters.length > 0 ? List.of(filters) : List.of();
  }

  public static EvictionPolicy resolveEvictionPolicy(Workflow workflow) {
    String workflowName = workflow.name();
    long ttlSeconds = workflow.evictionTtlSeconds();
    if (ttlSeconds <= 0) {
      throw new HatchetStateException(
          HatchetErrorCode.EVICTION_POLICY_INVALID,
          "evictionTtlSeconds must be positive in workflow '"
              + workflowName
              + "', got: "
              + ttlSeconds);
    }
    int priority = workflow.evictionPriority();
    if (priority < 0) {
      throw new HatchetStateException(
          HatchetErrorCode.EVICTION_POLICY_INVALID,
          "evictionPriority must be >= 0 in workflow '" + workflowName + "', got: " + priority);
    }
    return EvictionPolicy.builder()
        .ttl(Duration.ofSeconds(ttlSeconds))
        .allowCapacityEviction(workflow.allowCapacityEviction())
        .priority(priority)
        .build();
  }

  private static List<MatchCondition> parseConditions(Method method) {
    List<MatchCondition> conditions = new ArrayList<>();

    SkipIf skipIf = method.getAnnotation(SkipIf.class);
    if (skipIf != null) {
      conditions.add(
          new MatchCondition.ParentOverrideCondition(
              skipIf.parent(),
              MatchCondition.ConditionAction.SKIP,
              skipIf.expr(),
              skipIf.orGroupId()));
    }

    CancelIf cancelIf = method.getAnnotation(CancelIf.class);
    if (cancelIf != null) {
      conditions.add(
          new MatchCondition.ParentOverrideCondition(
              cancelIf.parent(),
              MatchCondition.ConditionAction.CANCEL,
              cancelIf.expr(),
              cancelIf.orGroupId()));
    }

    SleepCondition[] sleeps = method.getAnnotationsByType(SleepCondition.class);
    for (SleepCondition sleep : sleeps) {
      conditions.add(new MatchCondition.SleepCondition(sleep.duration(), sleep.orGroupId()));
    }

    UserEventCondition[] events = method.getAnnotationsByType(UserEventCondition.class);
    for (UserEventCondition event : events) {
      conditions.add(
          new MatchCondition.UserEventCondition(
              event.eventKey(), event.scope(), event.orGroupId()));
    }

    return List.copyOf(conditions);
  }

  private static void validateOnFailureStep(
      String workflowName, String onFailureStep, List<StepDefinition> steps) {
    if (onFailureStep == null || onFailureStep.isEmpty()) {
      return;
    }
    for (StepDefinition s : steps) {
      if (onFailureStep.equals(s.readableId()) || onFailureStep.equals(s.actionId())) {
        return;
      }
    }
    throw new HatchetStateException(
        HatchetErrorCode.ON_FAILURE_STEP_NOT_FOUND,
        "onFailureStep '" + onFailureStep + "' not found in workflow '" + workflowName + "'");
  }

  private static void validateParentReferences(String workflowName, List<StepDefinition> steps) {
    Set<String> readableIds = extractReadableIds(steps);
    for (StepDefinition s : steps) {
      for (String parent : s.parents()) {
        if (!readableIds.contains(parent)) {
          throw new HatchetStateException(
              HatchetErrorCode.PARENT_OUTPUT_MISSING,
              "parent step '" + parent + "' not found in workflow '" + workflowName + "'");
        }
      }
    }
  }

  private static void validateConditions(String workflowName, List<StepDefinition> steps) {
    Set<String> readableIds = extractReadableIds(steps);
    for (StepDefinition s : steps) {
      ConditionsValidator.validate(workflowName, s.readableId(), s.conditions(), readableIds);
    }
  }

  private static Set<String> extractReadableIds(List<StepDefinition> steps) {
    Set<String> readableIds = new HashSet<>();
    for (StepDefinition s : steps) {
      readableIds.add(s.readableId());
    }
    return readableIds;
  }
}
