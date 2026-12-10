/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StepAnnotationTest {

  static final class ExplicitStepFixture {

    @Step(
        actionId = "wf:stepB",
        parents = {"stepA", "stepX"},
        readableId = "stepB")
    public Object stepB(StepContext ctx) {
      return null;
    }
  }

  static final class DefaultStepFixture {

    @Step(actionId = "wf:stepA")
    public Object stepA(StepContext ctx) {
      return null;
    }
  }

  @Test
  void shouldParseExplicitParentsAndReadableId() throws NoSuchMethodException {
    Step step = stepAnnotation(ExplicitStepFixture.class, "stepB");

    assertThat(step.parents()).containsExactly("stepA", "stepX");
    assertThat(step.readableId()).isEqualTo("stepB");
    assertThat(step.actionId()).isEqualTo("wf:stepB");
  }

  @Test
  void shouldDefaultParentsToEmptyArray() throws NoSuchMethodException {
    Step step = stepAnnotation(DefaultStepFixture.class, "stepA");

    assertThat(step.parents()).isEmpty();
  }

  @Test
  void shouldDefaultReadableIdToEmptyString() throws NoSuchMethodException {
    Step step = stepAnnotation(DefaultStepFixture.class, "stepA");

    assertThat(step.readableId()).isEmpty();
  }

  private static Step stepAnnotation(Class<?> fixture, String methodName)
      throws NoSuchMethodException {
    Method method = fixture.getDeclaredMethod(methodName, StepContext.class);
    return method.getAnnotation(Step.class);
  }
}
