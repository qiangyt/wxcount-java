/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UnicastSelectorTest {

  private SubscriberRegistration createSubscription(String beanName, int priority) {
    try {

      var method = TestHandler.class.getDeclaredMethod("handle", Object.class);
      return new SubscriberRegistration(
          new TestHandler(beanName), method, Object.class, ExecMode.SYNC, priority);
    } catch (NoSuchMethodException e) {
      throw new RuntimeException(e);
    }
  }

  private List<SubscriberRegistration> createSubscriptions(int count, int basePriority) {
    return createSubscriptions(count, basePriority, 0);
  }

  private List<SubscriberRegistration> createSubscriptions(int count, int basePriority, int step) {
    var subs = new java.util.ArrayList<SubscriberRegistration>();
    for (int i = 0; i < count; i++) {
      subs.add(createSubscription("handler-" + i, basePriority + i * step));
    }
    return List.copyOf(subs);
  }

  @Nested
  @DisplayName("SoleSelector tests")
  class SoleSelectorTest {

    private final UnicastSelector selector = new SoleSelector();

    @Test
    @DisplayName("A single subscriber returns that subscriber")
    void selectSingleSubscriber() {
      var subs = createSubscriptions(1, 0);
      var def = createDomainEventDef(UnicastStrategy.SOLE);

      var result = selector.select(subs, def);

      assertSame(subs.get(0), result);
    }

    @Test
    @DisplayName(
        "Multiple subscribers still return the first one (validation is SubscriberRegistry's responsibility)")
    void selectMultipleSubscribersReturnsFirst() {
      var subs = createSubscriptions(3, 0);
      var def = createDomainEventDef(UnicastStrategy.SOLE);

      var result = selector.select(subs, def);

      assertSame(subs.get(0), result);
    }
  }

  @Nested
  @DisplayName("RoundRobinSelector tests")
  class RoundRobinSelectorTest {

    private final UnicastSelector selector = new RoundRobinSelector();

    @Test
    @DisplayName("Two subscribers are selected alternately")
    void roundRobinTwoSubscribers() {
      var subs = createSubscriptions(2, 0);
      var def = createDomainEventDef(UnicastStrategy.ROUND_ROBIN);

      var first = selector.select(subs, def);
      var second = selector.select(subs, def);

      assertNotSame(first, second);
      assertTrue(subs.contains(first));
      assertTrue(subs.contains(second));
    }

    @Test
    @DisplayName("Three subscribers rotate in a deterministic order")
    void roundRobinThreeSubscribersDeterministic() {
      var subs = createSubscriptions(3, 0);
      var def = createDomainEventDef(UnicastStrategy.ROUND_ROBIN);

      assertEquals(subs.get(0), selector.select(subs, def));
      assertEquals(subs.get(1), selector.select(subs, def));
      assertEquals(subs.get(2), selector.select(subs, def));

      assertEquals(subs.get(0), selector.select(subs, def));
      assertEquals(subs.get(1), selector.select(subs, def));
    }

    @Test
    @DisplayName("A single subscriber is always returned")
    void roundRobinSingleSubscriber() {
      var subs = createSubscriptions(1, 0);
      var def = createDomainEventDef(UnicastStrategy.ROUND_ROBIN);

      for (int i = 0; i < 5; i++) {
        assertSame(subs.get(0), selector.select(subs, def));
      }
    }
  }

  @Nested
  @DisplayName("PrioritySelector tests")
  class PrioritySelectorTest {

    private final UnicastSelector selector = new PrioritySelector();

    @Test
    @DisplayName("Selects the highest-priority subscriber")
    void selectHighestPriority() {
      var subs = createSubscriptions(3, 0, 1);
      var def = createDomainEventDef(UnicastStrategy.PRIORITY);

      var result = selector.select(subs, def);

      assertEquals(2, result.priority());
      assertEquals("handler-2", ((TestHandler) result.bean()).name);
    }

    @Test
    @DisplayName("Negative priorities are compared correctly")
    void selectWithNegativePriority() {
      var subs =
          List.of(
              createSubscription("low", -10),
              createSubscription("medium", -5),
              createSubscription("high", 0));
      var def = createDomainEventDef(UnicastStrategy.PRIORITY);

      var result = selector.select(subs, def);

      assertEquals(0, result.priority());
    }

    @Test
    @DisplayName("A single subscriber returns that subscriber")
    void selectSingleSubscriber() {
      var subs = createSubscriptions(1, 5);
      var def = createDomainEventDef(UnicastStrategy.PRIORITY);

      var result = selector.select(subs, def);

      assertSame(subs.get(0), result);
    }
  }

  @Nested
  @DisplayName("Edge case tests")
  class EdgeCaseTest {

    @Test
    @DisplayName("An empty list throws an exception")
    void emptyListThrows() {
      var selector = new SoleSelector();
      var def = createDomainEventDef(UnicastStrategy.SOLE);

      assertThrows(IndexOutOfBoundsException.class, () -> selector.select(List.of(), def));
    }

    @Test
    @DisplayName("RoundRobin with an empty list throws an exception")
    void roundRobinEmptyListThrows() {
      var selector = new RoundRobinSelector();
      var def = createDomainEventDef(UnicastStrategy.ROUND_ROBIN);

      assertThrows(ArithmeticException.class, () -> selector.select(List.of(), def));
    }

    @Test
    @DisplayName("Priority with an empty list throws an exception")
    void priorityEmptyListThrows() {
      var selector = new PrioritySelector();
      var def = createDomainEventDef(UnicastStrategy.PRIORITY);

      assertThrows(NoSuchElementException.class, () -> selector.select(List.of(), def));
    }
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

  private DomainEventDef createDomainEventDef(UnicastStrategy strategy) {
    return new DomainEventDef(
        "test.event", EventScope.IN_PROCESS, EventCast.UNICAST, strategy, false, true);
  }
}
