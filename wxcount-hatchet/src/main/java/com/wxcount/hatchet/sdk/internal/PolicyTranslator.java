/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.hatchet.v1.workflows.V1WorkflowsProto.CreateTaskOpts;
import com.hatchet.v1.workflows.V1WorkflowsProto.CreateTaskRateLimit;
import com.hatchet.workflows.WorkflowsProto.ConcurrencyLimitStrategy;
import com.hatchet.workflows.WorkflowsProto.CreateStepRateLimit;
import com.hatchet.workflows.WorkflowsProto.CreateWorkflowStepOpts;
import com.hatchet.workflows.WorkflowsProto.CreateWorkflowVersionOpts;
import com.hatchet.workflows.WorkflowsProto.RateLimitDuration;
import com.hatchet.workflows.WorkflowsProto.WorkflowConcurrencyOpts;
import com.wxcount.hatchet.sdk.Concurrency;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.RateLimit;
import com.wxcount.hatchet.sdk.RetryPolicy;
import com.wxcount.hatchet.sdk.StepPolicy;
import com.wxcount.hatchet.sdk.Timeout;
import com.wxcount.hatchet.sdk.WorkflowPolicy;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@SuppressWarnings({"PMD.GodClass", "PMD.UseUnderscoresInNumericLiterals"})
public final class PolicyTranslator {

  private static final Pattern INPUT_KEY_PATTERN =
      Pattern.compile("^\\$\\{input\\.(\\w+(?:\\.\\w+)*)\\}$");

  private PolicyTranslator() {}

  public static CreateWorkflowVersionOpts.Builder translateWorkflow(WorkflowPolicy policy) {
    if (policy == null) {
      throw new HatchetArgumentException("policy must not be null");
    }
    CreateWorkflowVersionOpts.Builder builder =
        CreateWorkflowVersionOpts.newBuilder().setDefaultPriority(policy.priority().value());

    if (policy.concurrency() != null) {
      builder.setConcurrency(translateWorkflowConcurrency(policy.concurrency()));
    }
    return builder;
  }

  public static CreateWorkflowStepOpts.Builder translateStep(
      StepPolicy step, WorkflowPolicy workflow) {
    if (workflow == null) {
      throw new HatchetArgumentException("workflow policy must not be null");
    }
    StepPolicy effective = step != null ? step : new StepPolicy(null, null, null, null);

    Timeout timeout = effective.timeout() != null ? effective.timeout() : workflow.timeout();
    RetryPolicy retry =
        effective.retryPolicy() != null ? effective.retryPolicy() : workflow.retryPolicy();
    RateLimit rateLimit = effective.rateLimit();

    CreateWorkflowStepOpts.Builder builder = CreateWorkflowStepOpts.newBuilder();
    builder.setTimeout(timeout.duration());
    builder.setRetries(retry.maxAttempts());
    builder.setBackoffFactor((float) retry.backoff().factor());
    builder.setBackoffMaxSeconds(retry.backoff().max());

    if (rateLimit != null) {
      builder.addRateLimits(RateLimitTranslator.toStepRateLimit(rateLimit));
    }

    return builder;
  }

  public static CreateTaskOpts.Builder translateTask(StepPolicy step, WorkflowPolicy workflow) {
    if (workflow == null) {
      throw new HatchetArgumentException("workflow policy must not be null");
    }
    StepPolicy effective = step != null ? step : new StepPolicy(null, null, null, null);

    Timeout timeout = effective.timeout() != null ? effective.timeout() : workflow.timeout();
    RetryPolicy retry =
        effective.retryPolicy() != null ? effective.retryPolicy() : workflow.retryPolicy();
    RateLimit rateLimit = effective.rateLimit();

    CreateTaskOpts.Builder builder = CreateTaskOpts.newBuilder();
    builder.setTimeout(timeout.duration());
    builder.setRetries(retry.maxAttempts());
    builder.setBackoffFactor((float) retry.backoff().factor());
    builder.setBackoffMaxSeconds(retry.backoff().max());

    if (rateLimit != null) {
      builder.addRateLimits(RateLimitTranslator.toTaskRateLimit(rateLimit));
    }
    return builder;
  }

  public static String translateKey(String spelKey) {
    if (spelKey == null || spelKey.isBlank()) {
      return "";
    }
    Matcher m = INPUT_KEY_PATTERN.matcher(spelKey);
    if (!m.matches()) {
      throw new HatchetArgumentException(
          "unsupported SpEL key expression: '"
              + spelKey
              + "' (only '${input.<field>}' supported in 0.7)");
    }
    return "input." + m.group(1);
  }

  static int parseDurationSeconds(String duration) {
    if (duration == null || duration.isBlank()) {
      throw new HatchetArgumentException("duration must not be null or blank");
    }
    String trimmed = duration.trim();
    try {
      if (trimmed.startsWith("PT")) {
        return (int) Duration.parse(trimmed).getSeconds();
      }
      return parseGoDurationSeconds(trimmed);
    } catch (DateTimeParseException | NumberFormatException e) {
      throw new HatchetArgumentException("invalid duration: '" + duration + "'", e);
    }
  }

  @SuppressWarnings("PMD.CyclomaticComplexity")
  private static int parseGoDurationSeconds(String s) {
    int total = 0;
    int i = 0;
    while (i < s.length()) {
      int numStart = i;
      while (i < s.length() && Character.isDigit(s.charAt(i))) {
        i++;
      }
      if (i == numStart) {
        throw new HatchetArgumentException("expected digit at index " + i + " in '" + s + "'");
      }
      int num = Integer.parseInt(s.substring(numStart, i));
      int unitStart = i;
      while (i < s.length() && Character.isLetter(s.charAt(i))) {
        i++;
      }
      String unit = s.substring(unitStart, i);
      total +=
          switch (unit) {
            case "s" -> num;
            case "m" -> num * 60;
            case "h" -> num * 3600;
            case "d" -> num * 86400;
            default ->
                throw new HatchetArgumentException(
                    "unsupported unit '" + unit + "' in '" + s + "'");
          };
    }
    return total;
  }

  private static WorkflowConcurrencyOpts translateWorkflowConcurrency(Concurrency concurrency) {
    WorkflowConcurrencyOpts.Builder builder =
        WorkflowConcurrencyOpts.newBuilder().setMaxRuns(concurrency.maxRuns());
    String celKey = translateKey(concurrency.key());
    if (!celKey.isEmpty()) {
      builder.setExpression(celKey);
    }
    builder.setLimitStrategy(ConcurrencyLimitStrategy.valueOf(concurrency.strategy().name()));
    return builder.build();
  }

  private static final class RateLimitTranslator {

    static CreateStepRateLimit toStepRateLimit(RateLimit rateLimit) {
      ResolvedRateLimit resolved = resolve(rateLimit);

      CreateStepRateLimit.Builder builder =
          CreateStepRateLimit.newBuilder()
              .setUnits(1)
              .setLimitValuesExpr(String.valueOf(resolved.units()));

      String celKey = resolved.celKey();
      boolean hasKey = !celKey.isEmpty();
      builder.setKey(hasKey ? celKey : "");
      if (hasKey) {
        builder.setKeyExpr(celKey);
      }
      builder.setDuration(RateLimitDuration.valueOf(resolved.durationBucket()));
      return builder.build();
    }

    static CreateTaskRateLimit toTaskRateLimit(RateLimit rateLimit) {
      ResolvedRateLimit resolved = resolve(rateLimit);

      CreateTaskRateLimit.Builder builder =
          CreateTaskRateLimit.newBuilder()
              .setUnits(1)
              .setLimitValuesExpr(String.valueOf(resolved.units()));

      String celKey = resolved.celKey();
      boolean hasKey = !celKey.isEmpty();
      builder.setKey(hasKey ? celKey : "");
      if (hasKey) {
        builder.setKeyExpr(celKey);
      }
      builder.setDuration(
          com.hatchet.v1.workflows.V1WorkflowsProto.RateLimitDuration.valueOf(
              resolved.durationBucket()));
      return builder.build();
    }

    private static ResolvedRateLimit resolve(RateLimit rateLimit) {
      return new ResolvedRateLimit(
          rateLimit.value(),
          translateKey(rateLimit.key()),
          parseWindowDuration(rateLimit.window()).name());
    }

    private record ResolvedRateLimit(int units, String celKey, String durationBucket) {}

    private static RateLimitDuration parseWindowDuration(String window) {
      int seconds = parseDurationSeconds(window);
      if (seconds <= 0) {
        throw new HatchetArgumentException("window must be positive: " + window);
      }
      if (seconds < 60) {
        return RateLimitDuration.SECOND;
      }
      if (seconds < 3600) {
        return RateLimitDuration.MINUTE;
      }
      if (seconds < 86400) {
        return RateLimitDuration.HOUR;
      }
      if (seconds < 604800) {
        return RateLimitDuration.DAY;
      }
      if (seconds < 2592000) {
        return RateLimitDuration.WEEK;
      }
      return RateLimitDuration.MONTH;
    }
  }
}
