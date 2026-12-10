/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.lang.annotation.Repeatable;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConditionAnnotationTest {

  static final class SingleSleepFixture {

    @SleepCondition(duration = "10m")
    public Object singleSleep(DurableContext ctx) {
      return null;
    }
  }

  static final class RepeatedSleepFixture {

    @SleepCondition(duration = "5m", orGroupId = "groupA")
    @SleepCondition(duration = "10m", orGroupId = "groupA")
    public Object repeatedSleep(DurableContext ctx) {
      return null;
    }
  }

  static final class NoConditionFixture {

    public Object noCondition(DurableContext ctx) {
      return null;
    }
  }

  static final class SingleEventFixture {

    @UserEventCondition(eventKey = "user:approve")
    public Object singleEvent(DurableContext ctx) {
      return null;
    }
  }

  static final class RepeatedEventFixture {

    @UserEventCondition(eventKey = "user:approve", orGroupId = "groupA")
    @UserEventCondition(eventKey = "user:reject", orGroupId = "groupA")
    public Object repeatedEvent(DurableContext ctx) {
      return null;
    }
  }

  static final class EventWithScopeFixture {

    @UserEventCondition(eventKey = "user:notify", scope = "tenant:abc")
    public Object eventWithScope(DurableContext ctx) {
      return null;
    }
  }

  static final class SkipIfDefaultFixture {

    @SkipIf(parent = "stepA", expr = "output.skip == true")
    public Object skipDefault(StepContext ctx) {
      return null;
    }
  }

  static final class SkipIfExplicitFixture {

    @SkipIf(parent = "stepA", expr = "output.skip == true", orGroupId = "g1")
    public Object skipExplicit(StepContext ctx) {
      return null;
    }
  }

  static final class CancelIfDefaultFixture {

    @CancelIf(parent = "stepA", expr = "output.status == 'ERROR'")
    public Object cancelDefault(StepContext ctx) {
      return null;
    }
  }

  static final class CancelIfExplicitFixture {

    @CancelIf(parent = "stepA", expr = "output.status == 'ERROR'", orGroupId = "g1")
    public Object cancelExplicit(StepContext ctx) {
      return null;
    }
  }

  @Test
  void sleepConditionShouldBeRepeatable() {
    assertThat(SleepCondition.class.isAnnotationPresent(Repeatable.class)).isTrue();
    Repeatable repeatable = SleepCondition.class.getAnnotation(Repeatable.class);
    assertThat(repeatable.value()).isEqualTo(SleepConditions.class);
  }

  @Test
  void userEventConditionShouldBeRepeatable() {
    assertThat(UserEventCondition.class.isAnnotationPresent(Repeatable.class)).isTrue();
    Repeatable repeatable = UserEventCondition.class.getAnnotation(Repeatable.class);
    assertThat(repeatable.value()).isEqualTo(UserEventConditions.class);
  }

  @Test
  void shouldParseSingleSleepCondition() throws NoSuchMethodException {
    SleepCondition condition = sleepAnnotation(SingleSleepFixture.class, "singleSleep");

    assertThat(condition.duration()).isEqualTo("10m");
    assertThat(condition.orGroupId()).isEmpty();
  }

  @Test
  void shouldParseSingleUserEventCondition() throws NoSuchMethodException {
    UserEventCondition condition = eventAnnotation(SingleEventFixture.class, "singleEvent");

    assertThat(condition.eventKey()).isEqualTo("user:approve");
    assertThat(condition.scope()).isEmpty();
    assertThat(condition.orGroupId()).isEmpty();
  }

  @Test
  void shouldParseUserEventConditionWithScope() throws NoSuchMethodException {
    UserEventCondition condition = eventAnnotation(EventWithScopeFixture.class, "eventWithScope");

    assertThat(condition.eventKey()).isEqualTo("user:notify");
    assertThat(condition.scope()).isEqualTo("tenant:abc");
    assertThat(condition.orGroupId()).isEmpty();
  }

  @Test
  void shouldParseRepeatedSleepConditions() throws NoSuchMethodException {
    SleepConditions container = sleepContainer(RepeatedSleepFixture.class, "repeatedSleep");

    assertThat(container).isNotNull();
    SleepCondition[] conditions = container.value();
    assertThat(conditions).hasSize(2);
    assertThat(conditions[0].duration()).isEqualTo("5m");
    assertThat(conditions[0].orGroupId()).isEqualTo("groupA");
    assertThat(conditions[1].duration()).isEqualTo("10m");
    assertThat(conditions[1].orGroupId()).isEqualTo("groupA");
  }

  @Test
  void shouldParseRepeatedSleepConditionsViaGetAnnotationsByType() throws NoSuchMethodException {
    SleepCondition[] conditions =
        sleepAnnotationsByType(RepeatedSleepFixture.class, "repeatedSleep");

    assertThat(conditions).hasSize(2);
    assertThat(conditions[0].duration()).isEqualTo("5m");
    assertThat(conditions[1].duration()).isEqualTo("10m");
  }

  @Test
  void shouldParseRepeatedUserEventConditions() throws NoSuchMethodException {
    UserEventConditions container = eventContainer(RepeatedEventFixture.class, "repeatedEvent");

    assertThat(container).isNotNull();
    UserEventCondition[] conditions = container.value();
    assertThat(conditions).hasSize(2);
    assertThat(conditions[0].eventKey()).isEqualTo("user:approve");
    assertThat(conditions[0].orGroupId()).isEqualTo("groupA");
    assertThat(conditions[1].eventKey()).isEqualTo("user:reject");
    assertThat(conditions[1].orGroupId()).isEqualTo("groupA");
  }

  @Test
  void shouldParseRepeatedUserEventConditionsViaGetAnnotationsByType()
      throws NoSuchMethodException {
    UserEventCondition[] conditions =
        eventAnnotationsByType(RepeatedEventFixture.class, "repeatedEvent");

    assertThat(conditions).hasSize(2);
    assertThat(conditions[0].eventKey()).isEqualTo("user:approve");
    assertThat(conditions[1].eventKey()).isEqualTo("user:reject");
  }

  @Test
  void skipIfOrGroupIdShouldDefaultToEmptyString() throws NoSuchMethodException {
    SkipIf skipIf = skipIfAnnotation(SkipIfDefaultFixture.class, "skipDefault");
    assertThat(skipIf.orGroupId()).isEmpty();
  }

  @Test
  void skipIfOrGroupIdShouldBeExplicitlySet() throws NoSuchMethodException {
    SkipIf skipIf = skipIfAnnotation(SkipIfExplicitFixture.class, "skipExplicit");
    assertThat(skipIf.orGroupId()).isEqualTo("g1");
  }

  @Test
  void cancelIfOrGroupIdShouldDefaultToEmptyString() throws NoSuchMethodException {
    CancelIf cancelIf = cancelIfAnnotation(CancelIfDefaultFixture.class, "cancelDefault");
    assertThat(cancelIf.orGroupId()).isEmpty();
  }

  @Test
  void cancelIfOrGroupIdShouldBeExplicitlySet() throws NoSuchMethodException {
    CancelIf cancelIf = cancelIfAnnotation(CancelIfExplicitFixture.class, "cancelExplicit");
    assertThat(cancelIf.orGroupId()).isEqualTo("g1");
  }

  @Test
  void sleepConditionOrGroupIdShouldDefaultToEmptyString() throws NoSuchMethodException {
    SleepCondition condition = sleepAnnotation(SingleSleepFixture.class, "singleSleep");
    assertThat(condition.orGroupId()).isEmpty();
  }

  @Test
  void userEventConditionOrGroupIdShouldDefaultToEmptyString() throws NoSuchMethodException {
    UserEventCondition condition = eventAnnotation(SingleEventFixture.class, "singleEvent");
    assertThat(condition.orGroupId()).isEmpty();
  }

  @Test
  void userEventConditionScopeShouldDefaultToEmptyString() throws NoSuchMethodException {
    UserEventCondition condition = eventAnnotation(SingleEventFixture.class, "singleEvent");
    assertThat(condition.scope()).isEmpty();
  }

  @Test
  void noAnnotationMethodShouldReturnNullForSleepCondition() throws NoSuchMethodException {
    Method method = method(NoConditionFixture.class, "noCondition");
    assertThat(method.getAnnotation(SleepCondition.class)).isNull();
    assertThat(method.getAnnotation(SleepConditions.class)).isNull();
  }

  @Test
  void noAnnotationMethodShouldReturnNullForUserEventCondition() throws NoSuchMethodException {
    Method method = method(NoConditionFixture.class, "noCondition");
    assertThat(method.getAnnotation(UserEventCondition.class)).isNull();
    assertThat(method.getAnnotation(UserEventConditions.class)).isNull();
  }

  private static Method method(Class<?> fixture, String methodName) throws NoSuchMethodException {
    return fixture.getDeclaredMethod(methodName, DurableContext.class);
  }

  private static SleepCondition sleepAnnotation(Class<?> fixture, String methodName)
      throws NoSuchMethodException {
    return method(fixture, methodName).getAnnotation(SleepCondition.class);
  }

  private static SleepConditions sleepContainer(Class<?> fixture, String methodName)
      throws NoSuchMethodException {
    return method(fixture, methodName).getAnnotation(SleepConditions.class);
  }

  private static SleepCondition[] sleepAnnotationsByType(Class<?> fixture, String methodName)
      throws NoSuchMethodException {
    return method(fixture, methodName).getAnnotationsByType(SleepCondition.class);
  }

  private static UserEventCondition eventAnnotation(Class<?> fixture, String methodName)
      throws NoSuchMethodException {
    return method(fixture, methodName).getAnnotation(UserEventCondition.class);
  }

  private static UserEventConditions eventContainer(Class<?> fixture, String methodName)
      throws NoSuchMethodException {
    return method(fixture, methodName).getAnnotation(UserEventConditions.class);
  }

  private static UserEventCondition[] eventAnnotationsByType(Class<?> fixture, String methodName)
      throws NoSuchMethodException {
    return method(fixture, methodName).getAnnotationsByType(UserEventCondition.class);
  }

  private static SkipIf skipIfAnnotation(Class<?> fixture, String methodName)
      throws NoSuchMethodException {
    Method m = fixture.getDeclaredMethod(methodName, StepContext.class);
    return m.getAnnotation(SkipIf.class);
  }

  private static CancelIf cancelIfAnnotation(Class<?> fixture, String methodName)
      throws NoSuchMethodException {
    Method m = fixture.getDeclaredMethod(methodName, StepContext.class);
    return m.getAnnotation(CancelIf.class);
  }
}
