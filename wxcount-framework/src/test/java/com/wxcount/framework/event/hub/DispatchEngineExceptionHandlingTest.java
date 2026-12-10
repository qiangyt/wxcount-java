/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("DispatchEngine exception isolation and observability tests")
class DispatchEngineExceptionHandlingTest {

  @DomainEvent(key = "test.event", scope = EventScope.IN_PROCESS, cast = EventCast.MULTICAST)
  record TestMulticastEvent(String data) {}

  static class SuccessSubscriber {
    private final AtomicBoolean called = new AtomicBoolean(false);

    @Subscribe(exec = ExecMode.SYNC)
    public void onEvent(Object event) {
      called.set(true);
    }

    boolean wasCalled() {
      return called.get();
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
  @DisplayName("Handler exception isolation")
  class HandlerExceptionIsolationTests {

    @Test
    @DisplayName("A single handler exception should not affect other handlers")
    void shouldNotAffectOtherHandlersWhenOneFails() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var successSubscriber = new SuccessSubscriber();
      var failingSubscriber = new FailingSubscriber();

      var method1 = successSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      var method2 = failingSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              successSubscriber, method1, TestMulticastEvent.class, ExecMode.SYNC, 0));
      registry.register(
          new SubscriberRegistration(
              failingSubscriber, method2, TestMulticastEvent.class, ExecMode.SYNC, 1));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("exception-isolation");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      assertTrue(successSubscriber.wasCalled(), "The successful handler should be invoked");
      assertTrue(failingSubscriber.wasCalled(), "The failing handler should also be invoked");
    }

    @Test
    @DisplayName("Handler exceptions should not propagate to the publisher")
    void shouldNotPropagateExceptionToPublisher() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var failingSubscriber = new FailingSubscriber();

      var method = failingSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              failingSubscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("no-propagation");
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
  @DisplayName("Handler exception metrics")
  class HandlerExceptionMetricsTests {

    @Test
    @DisplayName("An error outcome metric should be recorded when a handler throws")
    void shouldRecordErrorMetricOnHandlerException() throws NoSuchMethodException {

      var meterRegistry = new SimpleMeterRegistry();
      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var failingSubscriber = new FailingSubscriber();

      var method = failingSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              failingSubscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine =
          new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8, meterRegistry);

      var event = new TestMulticastEvent("error-metric");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      var counter = meterRegistry.find("eventhub.handler.invoke.count").counter();
      assertNotNull(counter, "The eventhub.handler.invoke.count metric should exist");
      assertEquals(1.0, counter.count(), "The error outcome count should be 1");
    }

    @Test
    @DisplayName("No error outcome metric should be recorded when a handler succeeds")
    void shouldNotRecordErrorMetricOnSuccess() throws NoSuchMethodException {

      var meterRegistry = new SimpleMeterRegistry();
      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var successSubscriber = new SuccessSubscriber();

      var method = successSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              successSubscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine =
          new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8, meterRegistry);

      var event = new TestMulticastEvent("success-metric");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      var counter = meterRegistry.find("eventhub.handler.invoke.count").counter();

      if (counter != null) {
        assertEquals(0.0, counter.count(), "The error outcome count should be 0 on success");
      }
    }
  }
}
