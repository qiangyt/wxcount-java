/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.hatchet.sdk.internal.CronValidator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HatchetCronWorkflowTest {

  @Test
  void from_workflowWithCron_shouldExtractCronExpression() {
    WorkflowDefinition def = WorkflowBuilder.from(CronWorkflow.class);
    assertThat(def.cron()).isEqualTo("0 */1 * * * *");
  }

  @Test
  void from_workflowWithoutCron_shouldHaveEmptyCron() {
    WorkflowDefinition def = WorkflowBuilder.from(NoCronWorkflow.class);
    assertThat(def.cron()).isEmpty();
  }

  @Test
  void validate_legalCronExpressions_shouldNotThrow() {

    assertThatNoException()
        .isThrownBy(
            () -> {
              CronValidator.validate("0 */1 * * * *");
              CronValidator.validate("0 0 9 * * MON");
              CronValidator.validate("30 14 1-28 * * *");
              CronValidator.validate("0,15,30,45 * * * * *");
              CronValidator.validate("0 0 0 1 JAN,FEB,JUL *");
              CronValidator.validate(null);
              CronValidator.validate("");
              CronValidator.validate("   ");
            });
  }

  @Test
  void validate_wrongFieldCount_shouldThrow() {
    assertThatThrownBy(() -> CronValidator.validate("0 * * * *"))
        .isInstanceOf(HatchetCronException.class)
        .hasMessageContaining("expected 6 fields");
    assertThatThrownBy(() -> CronValidator.validate("0 0 0 * * * *"))
        .isInstanceOf(HatchetCronException.class);
  }

  @Test
  void validate_invalidFieldChars_shouldThrow() {
    assertThatThrownBy(() -> CronValidator.validate("0 X * * * *"))
        .isInstanceOf(HatchetCronException.class)
        .hasMessageContaining("invalid cron field");
    assertThatThrownBy(() -> CronValidator.validate("0 ! * * * *"))
        .isInstanceOf(HatchetCronException.class);
  }

  @Test
  void from_workflowWithInvalidCron_shouldThrowAtParseTime() {
    assertThatThrownBy(() -> WorkflowBuilder.from(InvalidCronWorkflow.class))
        .isInstanceOf(HatchetCronException.class)
        .hasMessageContaining("invalid cron");
  }

  @Workflow(name = "cron-sample", version = "v1", cron = "0 */1 * * * *")
  static final class CronWorkflow {

    @Step(actionId = "cron-sample:tick", order = 1)
    public void tick(StepContext ctx) {}
  }

  @Workflow(name = "no-cron", version = "v1")
  static final class NoCronWorkflow {

    @Step(actionId = "no-cron:one", order = 1)
    public void one(StepContext ctx) {}
  }

  @Workflow(name = "bad-cron", version = "v1", cron = "not valid cron")
  static final class InvalidCronWorkflow {}
}
