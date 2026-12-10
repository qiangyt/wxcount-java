/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("DispatchEngine dispatch engine tests")
class DispatchEngineTest {

  @DomainEvent(key = "test.event", scope = EventScope.IN_PROCESS, cast = EventCast.MULTICAST)
  record TestMulticastEvent(String data) {}

  @DomainEvent(
      key = "test.unicast",
      scope = EventScope.IN_PROCESS,
      cast = EventCast.UNICAST,
      unicast = UnicastStrategy.SOLE)
  record TestUnicastEvent(String data) {}

  static class TestSubscriber {
    private final AtomicBoolean called = new AtomicBoolean(false);
    private final AtomicInteger callCount = new AtomicInteger(0);
    private Object lastEvent;

    @Subscribe(exec = ExecMode.SYNC)
    public void onEvent(Object event) {
      called.set(true);
      callCount.incrementAndGet();
      lastEvent = event;
    }

    boolean wasCalled() {
      return called.get();
    }

    int getCallCount() {
      return callCount.get();
    }

    Object getLastEvent() {
      return lastEvent;
    }
  }

  static class FailingSubscriber {
    private final AtomicBoolean called = new AtomicBoolean(false);

    @Subscribe(exec = ExecMode.SYNC)
    public void onEvent(Object event) {
      called.set(true);
      throw new RuntimeException("Simulated handler exception");
    }

    boolean wasCalled() {
      return called.get();
    }
  }

  @Nested
  @DisplayName("publish within a transaction registers afterCommit")
  class AfterCommitRegistrationTests {

    @Test
    @DisplayName(
        "publish within a transaction should register an afterCommit callback and dispatch after commit")
    void shouldRegisterAfterCommitCallbackInTransaction() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      TransactionSynchronizationManager.initSynchronization();

      var event = new TestMulticastEvent("test-data");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      var synchronizations = TransactionSynchronizationManager.getSynchronizations();
      assertEquals(1, synchronizations.size(), "There should be 1 registered synchronization");

      assertFalse(
          subscriber.wasCalled(), "Should not dispatch before the transaction is committed");

      for (TransactionSynchronization sync : synchronizations) {
        sync.afterCommit();
      }

      assertTrue(subscriber.wasCalled(), "Should dispatch after the transaction is committed");
      assertEquals(1, subscriber.getCallCount());

      TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    @DisplayName("Events should not be dispatched on rollback")
    void shouldNotDispatchOnRollback() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      TransactionSynchronizationManager.initSynchronization();

      var event = new TestMulticastEvent("test-data");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      var synchronizations = TransactionSynchronizationManager.getSynchronizations();
      assertEquals(1, synchronizations.size());

      for (TransactionSynchronization sync : synchronizations) {
        sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
      }

      assertFalse(subscriber.wasCalled(), "Should not dispatch when the transaction rolls back");

      TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    @DisplayName(
        "chainDepth in the afterCommit callback should use the captured value instead of ThreadLocal")
    void shouldUseCapturedDepthInAfterCommit() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      dispatchEngine.setChainDepthForTesting(5);

      TransactionSynchronizationManager.initSynchronization();

      var event = new TestMulticastEvent("captured-depth");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      var synchronizations = TransactionSynchronizationManager.getSynchronizations();
      assertEquals(1, synchronizations.size());

      for (TransactionSynchronization sync : synchronizations) {
        sync.afterCommit();
      }

      assertEquals(
          5,
          dispatchEngine.currentChainDepth(),
          "Depth should be restored to the original value after dispatch completes");

      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Nested
  @DisplayName("Immediate dispatch without a transaction")
  class NoTransactionDispatchTests {

    @Test
    @DisplayName("Events should be dispatched immediately when there is no transaction")
    void shouldDispatchImmediatelyWithoutTransaction() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("immediate-dispatch");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      assertTrue(
          subscriber.wasCalled(), "Should dispatch immediately when there is no transaction");
      assertEquals(1, subscriber.getCallCount());
    }

    @Test
    @DisplayName("MULTICAST events should be published via the Spring publisher")
    void multicastEventShouldPublishViaSpringPublisher() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("multicast-test");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      verify(springPublisher, times(1)).publishEvent(event);
      assertTrue(subscriber.wasCalled());
    }

    @Test
    @DisplayName("UNICAST events should select a subscriber via UnicastSelector")
    void unicastEventShouldSelectSubscriberViaSelector() throws Exception {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      var registration =
          new SubscriberRegistration(subscriber, method, TestUnicastEvent.class, ExecMode.SYNC, 0);
      registry.register(registration);

      when(unicastSelector.select(anyList(), any())).thenReturn(registration);

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestUnicastEvent("unicast-test");
      var def =
          new DomainEventDef(
              "test.unicast",
              EventScope.IN_PROCESS,
              EventCast.UNICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      verify(unicastSelector, times(1)).select(anyList(), eq(def));
      assertTrue(subscriber.wasCalled());

      verify(springPublisher, never()).publishEvent(any());
    }
  }

  @Nested
  @DisplayName("Chain depth protection")
  class ChainDepthProtectionTests {

    @Test
    @DisplayName("An exception should be thrown when the event chain depth exceeds the limit")
    void shouldThrowWhenChainDepthExceedsLimit() {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("deep-chain");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      assertThrows(
          EventHubException.class,
          () -> {
            dispatchEngine.dispatch(event, def, 9);
          });
    }

    @Test
    @DisplayName("Events should dispatch normally when the chain depth equals the limit")
    void shouldDispatchWhenChainDepthEqualsLimit() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("boundary-depth");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      assertDoesNotThrow(
          () -> {
            dispatchEngine.dispatch(event, def, 8);
          });
      assertTrue(subscriber.wasCalled());
    }

    @Test
    @DisplayName("currentChainDepth should return the chain depth of the current thread")
    void currentChainDepthShouldReturnCurrentThreadDepth() {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      assertEquals(0, dispatchEngine.currentChainDepth());
    }
  }

  @Nested
  @DisplayName("afterCommit cross-thread passing")
  class AfterCommitCrossThreadTests {

    @Test
    @DisplayName(
        "chainDepth in the afterCommit callback should use the captured value instead of ThreadLocal")
    void shouldUseCapturedDepthInAfterCommit() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      dispatchEngine.setChainDepthForTesting(5);

      var event = new TestMulticastEvent("captured-depth");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      assertEquals(
          5,
          dispatchEngine.currentChainDepth(),
          "Depth should be restored to the original value after dispatch completes");
    }
  }
}
