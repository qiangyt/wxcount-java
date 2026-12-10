/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.hatchet.workflows.WorkflowsProto.CreateStepRateLimit;
import com.hatchet.workflows.WorkflowsProto.CreateWorkflowStepOpts;
import com.hatchet.workflows.WorkflowsProto.RateLimitDuration;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.RateLimit;
import com.wxcount.hatchet.sdk.StepPolicy;
import com.wxcount.hatchet.sdk.WorkflowPolicy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HatchetPolicyRateLimitTest {

  @Test
  void translateStep_rateLimitWithKey_shouldPopulateAllFields() {
    WorkflowPolicy workflow = new WorkflowPolicy(null, null, null, null);
    StepPolicy step =
        new StepPolicy(null, null, RateLimitClass.class.getAnnotation(RateLimit.class), null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);

    assertThat(builder.getRateLimitsCount()).isEqualTo(1);
    CreateStepRateLimit rl = builder.getRateLimits(0);

    assertThat(rl.getUnits()).isEqualTo(1);
    assertThat(rl.getLimitValuesExpr()).isEqualTo("100");
    assertThat(rl.getDurationValue()).isEqualTo(RateLimitDuration.MINUTE_VALUE);
    assertThat(rl.getKeyExpr()).isEqualTo("input.userId");
  }

  @Test
  void translateStep_rateLimitWithoutKey_shouldHaveEmptyKeyExpr() {
    WorkflowPolicy workflow = new WorkflowPolicy(null, null, null, null);
    StepPolicy step =
        new StepPolicy(null, null, RateLimitEmpty.class.getAnnotation(RateLimit.class), null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);

    CreateStepRateLimit rl = builder.getRateLimits(0);
    assertThat(rl.getUnits()).isEqualTo(1);
    assertThat(rl.getLimitValuesExpr()).isEqualTo("10");
    assertThat(rl.getKeyExpr()).isEmpty();
  }

  @Test
  void translateStep_defaultRateLimit_shouldMapToSecondDuration() {
    WorkflowPolicy workflow = new WorkflowPolicy(null, null, null, null);
    StepPolicy step =
        new StepPolicy(null, null, RateLimitEmpty.class.getAnnotation(RateLimit.class), null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);

    CreateStepRateLimit rl = builder.getRateLimits(0);
    assertThat(rl.getDurationValue()).isEqualTo(RateLimitDuration.SECOND_VALUE);
  }

  @Test
  void translateStep_variousWindows_shouldMapToCorrectDurationBucket() {
    assertWindowBucket("30s", RateLimitDuration.SECOND_VALUE);
    assertWindowBucket("59s", RateLimitDuration.SECOND_VALUE);
    assertWindowBucket("60s", RateLimitDuration.MINUTE_VALUE);
    assertWindowBucket("59m", RateLimitDuration.MINUTE_VALUE);
    assertWindowBucket("1h", RateLimitDuration.HOUR_VALUE);
    assertWindowBucket("23h", RateLimitDuration.HOUR_VALUE);
    assertWindowBucket("24h", RateLimitDuration.DAY_VALUE);
    assertWindowBucket("6d", RateLimitDuration.DAY_VALUE);
    assertWindowBucket("7d", RateLimitDuration.WEEK_VALUE);
    assertWindowBucket("29d", RateLimitDuration.WEEK_VALUE);
    assertWindowBucket("30d", RateLimitDuration.MONTH_VALUE);
  }

  private static void assertWindowBucket(String window, int expectedDurationValue) {
    WorkflowPolicy workflow = new WorkflowPolicy(null, null, null, null);
    StepPolicy step =
        new StepPolicy(
            null,
            null,
            new RateLimit() {
              @Override
              public int value() {
                return 1;
              }

              @Override
              public String window() {
                return window;
              }

              @Override
              public String key() {
                return "";
              }

              @Override
              public Class<RateLimit> annotationType() {
                return RateLimit.class;
              }
            },
            null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);
    assertThat(builder.getRateLimits(0).getDurationValue()).isEqualTo(expectedDurationValue);
  }

  @Test
  void translateStep_zeroOrNegativeWindow_shouldThrow() {
    WorkflowPolicy workflow = new WorkflowPolicy(null, null, null, null);
    StepPolicy step =
        new StepPolicy(
            null,
            null,
            new RateLimit() {
              @Override
              public int value() {
                return 1;
              }

              @Override
              public String window() {
                return "0s";
              }

              @Override
              public String key() {
                return "";
              }

              @Override
              public Class<RateLimit> annotationType() {
                return RateLimit.class;
              }
            },
            null);

    assertThatThrownBy(() -> PolicyTranslator.translateStep(step, workflow))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("window must be positive");
  }

  @Test
  void translateStep_noRateLimit_shouldHaveEmptyList() {
    WorkflowPolicy workflow = new WorkflowPolicy(null, null, null, null);
    StepPolicy step = new StepPolicy(null, null, null, null);

    CreateWorkflowStepOpts.Builder builder = PolicyTranslator.translateStep(step, workflow);

    assertThat(builder.getRateLimitsCount()).isEqualTo(0);
  }

  @RateLimit(value = 100, window = "1m", key = "${input.userId}")
  static final class RateLimitClass {}

  @RateLimit(value = 10, window = "1s", key = "")
  static final class RateLimitEmpty {}
}
