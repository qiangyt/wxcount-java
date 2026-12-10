/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DurableTaskAnnotationTest {

  static final class ExplicitDurableTaskFixture {

    @DurableTask(
        actionId = "wf:sleep-demo",
        readableId = "sleep-step",
        parents = {"init-step"},
        timeout = "1h")
    public void sleepStep(Object ctx) {

    }
  }

  static final class DefaultDurableTaskFixture {

    @DurableTask(actionId = "wf:default-step")
    public void defaultStep(Object ctx) {

    }
  }

  @Test
  void shouldParseExplicitAttributes() throws NoSuchMethodException {
    DurableTask task = taskAnnotation(ExplicitDurableTaskFixture.class, "sleepStep");

    assertThat(task.actionId()).isEqualTo("wf:sleep-demo");
    assertThat(task.readableId()).isEqualTo("sleep-step");
    assertThat(task.parents()).containsExactly("init-step");
    assertThat(task.timeout()).isEqualTo("1h");
  }

  @Test
  void shouldDefaultParentsToEmptyArray() throws NoSuchMethodException {
    DurableTask task = taskAnnotation(DefaultDurableTaskFixture.class, "defaultStep");

    assertThat(task.parents()).isEmpty();
  }

  @Test
  void shouldDefaultReadableIdToEmptyString() throws NoSuchMethodException {
    DurableTask task = taskAnnotation(DefaultDurableTaskFixture.class, "defaultStep");

    assertThat(task.readableId()).isEmpty();
  }

  @Test
  void shouldDefaultTimeoutTo24h() throws NoSuchMethodException {
    DurableTask task = taskAnnotation(DefaultDurableTaskFixture.class, "defaultStep");

    assertThat(task.timeout()).isEqualTo("24h");
  }

  @Test
  void shouldHaveRuntimeRetention() {
    Retention retention = DurableTask.class.getAnnotation(Retention.class);

    assertThat(retention).isNotNull();
    assertThat(retention.value()).isEqualTo(RetentionPolicy.RUNTIME);
  }

  @Test
  void shouldTargetMethodOnly() {
    Target target = DurableTask.class.getAnnotation(Target.class);

    assertThat(target).isNotNull();
    assertThat(target.value()).containsExactly(ElementType.METHOD);
  }

  private static DurableTask taskAnnotation(Class<?> fixture, String methodName)
      throws NoSuchMethodException {
    Method method = fixture.getDeclaredMethod(methodName, Object.class);
    return method.getAnnotation(DurableTask.class);
  }
}
