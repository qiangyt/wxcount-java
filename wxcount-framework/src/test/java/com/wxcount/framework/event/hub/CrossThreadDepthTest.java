/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("Chain depth counting across afterCommit threads tests")
class CrossThreadDepthTest {

  @DomainEvent(key = "test.event", scope = EventScope.IN_PROCESS, cast = EventCast.MULTICAST)
  record TestMulticastEvent(String data) {}

  static class DepthCapturingSubscriber {
    private final AtomicInteger receivedDepth = new AtomicInteger(-1);
    private final CountDownLatch latch = new CountDownLatch(1);

    @Subscribe(exec = ExecMode.SYNC)
    public void onEvent(Object event, EventMeta meta) {
      receivedDepth.set(meta.getChainDepth());
      latch.countDown();
    }

    int getReceivedDepth() throws InterruptedException {
      boolean called = latch.await(10, TimeUnit.SECONDS);
      if (!called) {
        throw new AssertionError("Handler not called within timeout");
      }
      return receivedDepth.get();
    }

    boolean wasCalled() {
      return receivedDepth.get() >= 0;
    }
  }

  static class AsyncDepthCapturingSubscriber {
    private final AtomicInteger receivedDepth = new AtomicInteger(-1);
    private final CountDownLatch latch = new CountDownLatch(1);

    @Subscribe(exec = ExecMode.ASYNC)
    public void onEvent(Object event, EventMeta meta) {
      receivedDepth.set(meta.getChainDepth());
      latch.countDown();
    }

    int getReceivedDepth() throws InterruptedException {
      boolean called = latch.await(10, TimeUnit.SECONDS);
      if (!called) {
        throw new AssertionError("Handler not called within timeout");
      }
      return receivedDepth.get();
    }
  }

  static class SelfRepublishingAsyncSubscriber {
    private final List<Integer> receivedDepths = Collections.synchronizedList(new ArrayList<>());
    private final CountDownLatch expectedLatch;
    private final CountDownLatch overflowLatch;
    private final int maxInvocations;
    private EventHub eventHub;

    SelfRepublishingAsyncSubscriber(int expectedInvocations, int maxInvocations) {
      this.expectedLatch = new CountDownLatch(expectedInvocations);
      this.overflowLatch = new CountDownLatch(expectedInvocations + 1);
      this.maxInvocations = maxInvocations;
    }

    void setEventHub(EventHub eventHub) {
      this.eventHub = eventHub;
    }

    @Subscribe(exec = ExecMode.ASYNC)
    public void onEvent(Object event, EventMeta meta) {
      receivedDepths.add(meta.getChainDepth());
      expectedLatch.countDown();
      overflowLatch.countDown();
      if (receivedDepths.size() < maxInvocations) {
        eventHub.publish(event);
      }
    }

    void awaitExpected() throws InterruptedException {
      if (!expectedLatch.await(10, TimeUnit.SECONDS)) {
        throw new AssertionError(
            "ASYNC event chain did not reach the expected invocation count within 10 seconds, actual: "
                + receivedDepths);
      }
    }

    boolean awaitOverflow() throws InterruptedException {
      return overflowLatch.await(2, TimeUnit.SECONDS);
    }

    List<Integer> getReceivedDepths() {
      return List.copyOf(receivedDepths);
    }
  }

  @AfterEach
  void tearDown() {

    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Nested
  @DisplayName("afterCommit callback uses the captured value")
  class AfterCommitUsesCapturedValueTests {

    @Test
    @DisplayName(
        "afterCommit callback should use the captured value instead of ThreadLocal when a transaction is active")
    void shouldUseCapturedDepthInAfterCommitCallback() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new DepthCapturingSubscriber();

      var method =
          subscriber.getClass().getDeclaredMethod("onEvent", Object.class, EventMeta.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      dispatchEngine.setChainDepthForTesting(5);

      TransactionSynchronizationManager.initSynchronization();

      var event = new TestMulticastEvent("with-tx");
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
      assertEquals(
          6,
          subscriber.getReceivedDepth(),
          "afterCommit callback should use the captured value currentDepth + 1 = 6");

      assertEquals(
          5,
          dispatchEngine.currentChainDepth(),
          "Depth should be restored to the original value after dispatch completes");

      TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    @DisplayName(
        "chainDepth should be restored to the original value after the afterCommit callback finishes")
    void shouldRestoreOriginalDepthAfterAfterCommit() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new DepthCapturingSubscriber();

      var method =
          subscriber.getClass().getDeclaredMethod("onEvent", Object.class, EventMeta.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      dispatchEngine.setChainDepthForTesting(3);

      TransactionSynchronizationManager.initSynchronization();

      var event = new TestMulticastEvent("restore-depth");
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
          3,
          dispatchEngine.currentChainDepth(),
          "Should be restored to the original value after the afterCommit callback finishes");

      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Nested
  @DisplayName("Cross-thread passing correctness")
  class CrossThreadPassingTests {

    @Test
    @DisplayName(
        "depth should be passed correctly when an ASYNC handler executes in the afterCommit callback")
    void shouldPassDepthToAsyncHandlerInAfterCommit() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var meterRegistry = new SimpleMeterRegistry();
      var taskExecutor = ForkJoinPool.commonPool();

      var subscriber = new AsyncDepthCapturingSubscriber();
      var method =
          subscriber.getClass().getDeclaredMethod("onEvent", Object.class, EventMeta.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.ASYNC, 0));

      var dispatchEngine =
          new DefaultDispatchEngine(
              springPublisher, registry, unicastSelector, 8, meterRegistry, taskExecutor);

      dispatchEngine.setChainDepthForTesting(2);

      TransactionSynchronizationManager.initSynchronization();

      var event = new TestMulticastEvent("async-handler");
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

      int receivedDepth = subscriber.getReceivedDepth();
      assertEquals(
          3,
          receivedDepth,
          "ASYNC handler should receive capturedDepth = 3 in the afterCommit callback");

      TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    @DisplayName("Each call should compute depth independently under concurrent invocations")
    void shouldCalculateDepthIndependentlyForConcurrentCalls() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var meterRegistry = new SimpleMeterRegistry();
      var taskExecutor = ForkJoinPool.commonPool();

      var subscriber1 = new AsyncDepthCapturingSubscriber();
      var subscriber2 = new AsyncDepthCapturingSubscriber();
      var subscriber3 = new AsyncDepthCapturingSubscriber();

      var method1 =
          subscriber1.getClass().getDeclaredMethod("onEvent", Object.class, EventMeta.class);
      registry.register(
          new SubscriberRegistration(
              subscriber1, method1, TestMulticastEvent.class, ExecMode.ASYNC, 0));

      var method2 =
          subscriber2.getClass().getDeclaredMethod("onEvent", Object.class, EventMeta.class);
      registry.register(
          new SubscriberRegistration(
              subscriber2, method2, TestMulticastEvent.class, ExecMode.ASYNC, 0));

      var method3 =
          subscriber3.getClass().getDeclaredMethod("onEvent", Object.class, EventMeta.class);
      registry.register(
          new SubscriberRegistration(
              subscriber3, method3, TestMulticastEvent.class, ExecMode.ASYNC, 0));

      var dispatchEngine =
          new DefaultDispatchEngine(
              springPublisher, registry, unicastSelector, 8, meterRegistry, taskExecutor);

      var event1 = new TestMulticastEvent("concurrent-1");
      var event2 = new TestMulticastEvent("concurrent-2");
      var event3 = new TestMulticastEvent("concurrent-3");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      var latch = new CountDownLatch(3);
      AtomicReference<Throwable> error = new AtomicReference<>();

      Runnable task1 =
          () -> {
            try {
              dispatchEngine.publishWithAfterCommit(event1, def);
            } catch (Throwable t) {
              error.set(t);
            } finally {
              latch.countDown();
            }
          };

      Runnable task2 =
          () -> {
            try {
              dispatchEngine.publishWithAfterCommit(event2, def);
            } catch (Throwable t) {
              error.set(t);
            } finally {
              latch.countDown();
            }
          };

      Runnable task3 =
          () -> {
            try {
              dispatchEngine.publishWithAfterCommit(event3, def);
            } catch (Throwable t) {
              error.set(t);
            } finally {
              latch.countDown();
            }
          };

      var thread1 = new Thread(task1);
      var thread2 = new Thread(task2);
      var thread3 = new Thread(task3);

      thread1.start();
      thread2.start();
      thread3.start();

      assertTrue(latch.await(10, TimeUnit.SECONDS), "All tasks should complete within 10 seconds");
      assertNull(error.get(), "There should be no exception");

      int receivedDepth1 = subscriber1.getReceivedDepth();
      int receivedDepth2 = subscriber2.getReceivedDepth();
      int receivedDepth3 = subscriber3.getReceivedDepth();

      assertEquals(
          1,
          receivedDepth1,
          "The first handler should receive depth=1 under concurrent invocations");
      assertEquals(
          1,
          receivedDepth2,
          "The second handler should receive depth=1 under concurrent invocations");
      assertEquals(
          1,
          receivedDepth3,
          "The third handler should receive depth=1 under concurrent invocations");
    }
  }

  @Nested
  @DisplayName("ASYNC chain depth guard")
  class AsyncChainDepthGuardTests {

    @Test
    @DisplayName(
        "Depth increments when an ASYNC handler publishes again; the chain terminates after exceeding maxChainDepth")
    void shouldEnforceChainDepthAcrossAsyncHandlers() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var meterRegistry = new SimpleMeterRegistry();
      var taskExecutor = ForkJoinPool.commonPool();

      var subscriber = new SelfRepublishingAsyncSubscriber(3, 20);
      var method =
          subscriber.getClass().getDeclaredMethod("onEvent", Object.class, EventMeta.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.ASYNC, 0));

      var dispatchEngine =
          new DefaultDispatchEngine(
              springPublisher, registry, unicastSelector, 3, meterRegistry, taskExecutor);
      subscriber.setEventHub(new DefaultEventHub(dispatchEngine));

      dispatchEngine.dispatch(
          new TestMulticastEvent("async-loop"),
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true));

      subscriber.awaitExpected();

      assertFalse(
          subscriber.awaitOverflow(),
          "The depth guard should terminate the event loop at depth>3; there should be no 4th invocation");
      assertEquals(
          List.of(1, 2, 3),
          subscriber.getReceivedDepths(),
          "ASYNC handler should receive an incrementing chainDepth at each level");
    }
  }
}
