/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompositeUnicastSelectorTest {

  private SoleSelector soleSelector;
  private RoundRobinSelector roundRobinSelector;
  private PrioritySelector prioritySelector;
  private CompositeUnicastSelector composite;

  private SubscriberRegistration subscriberA;
  private SubscriberRegistration subscriberB;

  @BeforeEach
  void setUp() throws NoSuchMethodException {
    soleSelector = spy(new SoleSelector());
    roundRobinSelector = spy(new RoundRobinSelector());
    prioritySelector = spy(new PrioritySelector());
    composite = new CompositeUnicastSelector(soleSelector, roundRobinSelector, prioritySelector);

    subscriberA = createSubscription("handler-a", 0);
    subscriberB = createSubscription("handler-b", 5);
  }

  @Test
  @DisplayName("SOLE delegates to SoleSelector; the other two selectors are not invoked")
  void soleDelegatesToSoleSelector() {
    var subs = List.of(subscriberA);
    var def =
        new DomainEventDef(
            "test.sole",
            EventScope.IN_PROCESS,
            EventCast.UNICAST,
            UnicastStrategy.SOLE,
            false,
            true);

    var result = composite.select(subs, def);

    assertThat(result).isSameAs(subscriberA);
    verify(soleSelector).select(subs, def);
    verify(roundRobinSelector, never()).select(subs, def);
    verify(prioritySelector, never()).select(subs, def);
  }

  @Test
  @DisplayName(
      "ROUND_ROBIN delegates to RoundRobinSelector; the other two selectors are not invoked")
  void roundRobinDelegatesToRoundRobinSelector() {
    var subs = List.of(subscriberA, subscriberB);
    var def =
        new DomainEventDef(
            "test.rr",
            EventScope.IN_PROCESS,
            EventCast.UNICAST,
            UnicastStrategy.ROUND_ROBIN,
            false,
            true);

    var result = composite.select(subs, def);

    assertThat(result).isIn(subscriberA, subscriberB);
    verify(roundRobinSelector).select(subs, def);
    verify(soleSelector, never()).select(subs, def);
    verify(prioritySelector, never()).select(subs, def);
  }

  @Test
  @DisplayName("PRIORITY delegates to PrioritySelector; the other two selectors are not invoked")
  void priorityDelegatesToPrioritySelector() {
    var subs = List.of(subscriberA, subscriberB);
    var def =
        new DomainEventDef(
            "test.priority",
            EventScope.IN_PROCESS,
            EventCast.UNICAST,
            UnicastStrategy.PRIORITY,
            false,
            true);

    var result = composite.select(subs, def);

    assertThat(result).isSameAs(subscriberB);
    verify(prioritySelector).select(subs, def);
    verify(soleSelector, never()).select(subs, def);
    verify(roundRobinSelector, never()).select(subs, def);
  }

  @Test
  @DisplayName(
      "PRIORITY with an empty list throws NoSuchElementException (no buffering, no fallback)")
  void priorityEmptyListPropagates() {
    var def = mock(DomainEventDef.class);
    when(def.unicast()).thenReturn(UnicastStrategy.PRIORITY);

    org.junit.jupiter.api.Assertions.assertThrows(
        java.util.NoSuchElementException.class, () -> composite.select(List.of(), def));

    verify(prioritySelector).select(List.of(), def);
    verify(soleSelector, never()).select(List.of(), def);
    verify(roundRobinSelector, never()).select(List.of(), def);
  }

  private SubscriberRegistration createSubscription(String beanName, int priority)
      throws NoSuchMethodException {
    Method method =
        CompositeUnicastSelectorTest.TestHandler.class.getDeclaredMethod("handle", Object.class);
    return new SubscriberRegistration(
        new CompositeUnicastSelectorTest.TestHandler(beanName),
        method,
        Object.class,
        ExecMode.SYNC,
        priority);
  }

  static class TestHandler {
    final String name;

    TestHandler(String name) {
      this.name = name;
    }

    @Subscribe(exec = ExecMode.SYNC, priority = 0)
    public void handle(Object evt) {

    }
  }
}
