/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("Handler exception isolation tests")
class HandlerExceptionIsolationTest {

  private ExecutorService currentExecutor;

  @AfterEach
  void cleanupExecutor() {
    if (currentExecutor != null && !currentExecutor.isShutdown()) {
      currentExecutor.shutdown();
      try {
        if (!currentExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
          currentExecutor.shutdownNow();
        }
      } catch (InterruptedException e) {
        currentExecutor.shutdownNow();
        Thread.currentThread().interrupt();
      }
    }
  }

  @DomainEvent(key = "test.event", scope = EventScope.IN_PROCESS, cast = EventCast.MULTICAST)
  record TestMulticastEvent(String data) {}

  static class SuccessSyncSubscriber {
    private final AtomicBoolean called = new AtomicBoolean(false);

    @Subscribe(exec = ExecMode.SYNC)
    public void onEvent(Object event) {
      called.set(true);
    }

    boolean wasCalled() {
      return called.get();
    }
  }

  static class FailingSyncSubscriber {
    private final AtomicBoolean called = new AtomicBoolean(false);

    @Subscribe(exec = ExecMode.SYNC)
    public void onEvent(Object event) {
      called.set(true);
      throw new RuntimeException("Simulated sync handler exception");
    }

    boolean wasCalled() {
      return called.get();
    }
  }

  static class SuccessAsyncSubscriber {
    private final AtomicBoolean called = new AtomicBoolean(false);

    @Subscribe(exec = ExecMode.ASYNC)
    public void onEvent(Object event) {
      called.set(true);
    }

    boolean wasCalled() {
      return called.get();
    }
  }

  static class FailingAsyncSubscriber {
    private final AtomicBoolean called = new AtomicBoolean(false);

    @Subscribe(exec = ExecMode.ASYNC)
    public void onEvent(Object event) {
      called.set(true);
      throw new RuntimeException("Simulated async handler exception");
    }

    boolean wasCalled() {
      return called.get();
    }
  }

  @Nested
  @DisplayName("SYNC handler exception isolation")
  class SyncHandlerExceptionIsolationTests {

    @Test
    @DisplayName("A single SYNC handler exception should not affect other handlers")
    void shouldNotAffectOtherSyncHandlersWhenOneFails() throws NoSuchMethodException {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var successSubscriber = new SuccessSyncSubscriber();
      var failingSubscriber = new FailingSyncSubscriber();

      var method1 = successSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      var method2 = failingSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              successSubscriber, method1, TestMulticastEvent.class, ExecMode.SYNC, 0));
      registry.register(
          new SubscriberRegistration(
              failingSubscriber, method2, TestMulticastEvent.class, ExecMode.SYNC, 1));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("sync-exception-isolation");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      assertTrue(successSubscriber.wasCalled(), "The successful SYNC handler should be invoked");
      assertTrue(failingSubscriber.wasCalled(), "The failing SYNC handler should also be invoked");
    }

    @Test
    @DisplayName("SYNC handler exceptions should not propagate to the publisher")
    void shouldNotPropagateSyncExceptionToPublisher() throws NoSuchMethodException {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var failingSubscriber = new FailingSyncSubscriber();

      var method = failingSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              failingSubscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("sync-no-propagation");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      assertDoesNotThrow(() -> dispatchEngine.dispatch(event, def));
    }
  }

  @Nested
  @DisplayName("ASYNC handler exception isolation")
  class AsyncHandlerExceptionIsolationTests {

    @Test
    @DisplayName("A single ASYNC handler exception should not affect other handlers")
    void shouldNotAffectOtherAsyncHandlersWhenOneFails() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var meterRegistry = new SimpleMeterRegistry();

      var taskExecutor = createEventHubTaskExecutor(meterRegistry);

      var successSubscriber = new SuccessAsyncSubscriber();
      var failingSubscriber = new FailingAsyncSubscriber();

      var method1 = successSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      var method2 = failingSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              successSubscriber, method1, TestMulticastEvent.class, ExecMode.ASYNC, 0));
      registry.register(
          new SubscriberRegistration(
              failingSubscriber, method2, TestMulticastEvent.class, ExecMode.ASYNC, 1));

      var dispatchEngine =
          new DefaultDispatchEngine(
              springPublisher, registry, unicastSelector, 8, meterRegistry, taskExecutor);

      var event = new TestMulticastEvent("async-exception-isolation");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      assertTrue(
          awaitAsyncExecution(List.of(successSubscriber, failingSubscriber), 5),
          "Async tasks should complete before the timeout");

      assertTrue(successSubscriber.wasCalled(), "The successful ASYNC handler should be invoked");
      assertTrue(failingSubscriber.wasCalled(), "The failing ASYNC handler should also be invoked");
    }

    @Test
    @DisplayName("ASYNC handler exceptions should not propagate to the publisher")
    void shouldNotPropagateAsyncExceptionToPublisher() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var meterRegistry = new SimpleMeterRegistry();

      var taskExecutor = createEventHubTaskExecutor(meterRegistry);
      var failingSubscriber = new FailingAsyncSubscriber();

      var method = failingSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              failingSubscriber, method, TestMulticastEvent.class, ExecMode.ASYNC, 0));

      var dispatchEngine =
          new DefaultDispatchEngine(
              springPublisher, registry, unicastSelector, 8, meterRegistry, taskExecutor);

      var event = new TestMulticastEvent("async-no-propagation");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      assertDoesNotThrow(() -> dispatchEngine.dispatch(event, def));

      assertTrue(awaitAsyncExecution(List.of(failingSubscriber), 5));
    }

    @Test
    @DisplayName("ASYNC handler exceptions should record an error outcome metric")
    void shouldRecordErrorMetricOnAsyncHandlerException() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var meterRegistry = new SimpleMeterRegistry();

      var taskExecutor = createEventHubTaskExecutor(meterRegistry);
      var failingSubscriber = new FailingAsyncSubscriber();

      var method = failingSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              failingSubscriber, method, TestMulticastEvent.class, ExecMode.ASYNC, 0));

      var dispatchEngine =
          new DefaultDispatchEngine(
              springPublisher, registry, unicastSelector, 8, meterRegistry, taskExecutor);

      var event = new TestMulticastEvent("async-error-metric");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      assertTrue(awaitAsyncExecution(List.of(failingSubscriber), 5));

      assertTrue(
          awaitMetricRecorded(meterRegistry, "eventhub.handler.invoke.count", 5),
          "The error outcome metric should be recorded before the timeout");

      var counter = meterRegistry.find("eventhub.handler.invoke.count").counter();
      assertNotNull(counter, "The eventhub.handler.invoke.count metric should exist");
      assertEquals(1.0, counter.count(), "The error outcome count should be 1");
    }
  }

  @Nested
  @DisplayName("Mixed handler exception isolation")
  class MixedHandlerExceptionIsolationTests {

    @Test
    @DisplayName("SYNC handler exceptions should not affect ASYNC handlers")
    void shouldNotAffectAsyncHandlerWhenSyncFails() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var meterRegistry = new SimpleMeterRegistry();

      var taskExecutor = createEventHubTaskExecutor(meterRegistry);
      var failingSyncSubscriber = new FailingSyncSubscriber();
      var successAsyncSubscriber = new SuccessAsyncSubscriber();

      var method1 = failingSyncSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      var method2 = successAsyncSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              failingSyncSubscriber, method1, TestMulticastEvent.class, ExecMode.SYNC, 0));
      registry.register(
          new SubscriberRegistration(
              successAsyncSubscriber, method2, TestMulticastEvent.class, ExecMode.ASYNC, 1));

      var dispatchEngine =
          new DefaultDispatchEngine(
              springPublisher, registry, unicastSelector, 8, meterRegistry, taskExecutor);

      var event = new TestMulticastEvent("mixed-exception-isolation");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      assertTrue(awaitAsyncExecution(List.of(failingSyncSubscriber, successAsyncSubscriber), 5));

      assertTrue(failingSyncSubscriber.wasCalled(), "The failing SYNC handler should be invoked");
      assertTrue(
          successAsyncSubscriber.wasCalled(), "The successful ASYNC handler should be invoked");
    }

    @Test
    @DisplayName("ASYNC handler exceptions should not affect SYNC handlers")
    void shouldNotAffectSyncHandlerWhenAsyncFails() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var meterRegistry = new SimpleMeterRegistry();

      var taskExecutor = createEventHubTaskExecutor(meterRegistry);
      var successSyncSubscriber = new SuccessSyncSubscriber();
      var failingAsyncSubscriber = new FailingAsyncSubscriber();

      var method1 = successSyncSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      var method2 = failingAsyncSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              successSyncSubscriber, method1, TestMulticastEvent.class, ExecMode.SYNC, 0));
      registry.register(
          new SubscriberRegistration(
              failingAsyncSubscriber, method2, TestMulticastEvent.class, ExecMode.ASYNC, 1));

      var dispatchEngine =
          new DefaultDispatchEngine(
              springPublisher, registry, unicastSelector, 8, meterRegistry, taskExecutor);

      var event = new TestMulticastEvent("mixed-async-fails");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      assertTrue(awaitAsyncExecution(List.of(successSyncSubscriber, failingAsyncSubscriber), 5));

      assertTrue(
          successSyncSubscriber.wasCalled(), "The successful SYNC handler should be invoked");
      assertTrue(
          failingAsyncSubscriber.wasCalled(), "The failing ASYNC handler should also be invoked");
    }
  }

  private boolean awaitMetricRecorded(
      MeterRegistry meterRegistry, String name, int timeoutSeconds) {
    long deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(timeoutSeconds);
    while (System.currentTimeMillis() < deadline) {
      var counter = meterRegistry.find(name).counter();
      if (counter != null && counter.count() >= 1.0) {
        return true;
      }
      try {
        Thread.sleep(50);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return false;
      }
    }
    return false;
  }

  private ExecutorService createEventHubTaskExecutor(MeterRegistry meterRegistry) {
    var executor =
        Executors.newFixedThreadPool(
            4,
            r -> {
              var thread = new Thread(r);
              thread.setName("eventhub-async-" + thread.getId());
              thread.setUncaughtExceptionHandler(
                  (t, ex) -> {

                    System.err.println("EventHub async handler exception on thread " + t.getName());
                    ex.printStackTrace(System.err);
                    meterRegistry
                        .counter("eventhub.handler.invoke.count", "outcome", "error")
                        .increment();
                  });
              return thread;
            });
    currentExecutor = executor;
    return executor;
  }

  private boolean awaitAsyncExecution(List<? extends Object> subscribers, int timeoutSeconds) {
    long deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(timeoutSeconds);
    while (System.currentTimeMillis() < deadline) {
      boolean allCalled = true;
      for (Object subscriber : subscribers) {

        try {
          var method = subscriber.getClass().getDeclaredMethod("wasCalled");
          method.setAccessible(true);
          if (!method.invoke(subscriber).equals(true)) {
            allCalled = false;
            break;
          }
        } catch (Exception e) {

          System.err.println(
              "Failed to check wasCalled() on "
                  + subscriber.getClass().getName()
                  + ": "
                  + e.getMessage());
          throw new RuntimeException("Reflection error checking subscriber state", e);
        }
      }
      if (allCalled) {
        return true;
      }
      try {
        Thread.sleep(50);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return false;
      }
    }
    return false;
  }
}
