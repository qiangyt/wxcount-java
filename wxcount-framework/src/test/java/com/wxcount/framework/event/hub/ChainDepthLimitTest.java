/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.concurrent.ForkJoinPool;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("Runtime chain depth limit tests")
class ChainDepthLimitTest {

  @DomainEvent(key = "test.event", scope = EventScope.IN_PROCESS, cast = EventCast.MULTICAST)
  record TestMulticastEvent(String data) {}

  @DomainEvent(
      key = "test.unicast",
      scope = EventScope.IN_PROCESS,
      cast = EventCast.UNICAST,
      unicast = UnicastStrategy.SOLE)
  record TestUnicastEvent(String data) {}

  @Nested
  @DisplayName("Depth exceeding the limit throws an exception")
  class DepthExceedsLimitTests {

    @Test
    @DisplayName("depth > maxChainDepth should throw EventHubException(EVENT_CHAIN_TOO_DEEP)")
    void shouldThrowEventHubExceptionWhenDepthExceedsMax() {

      var springPublisher = mock(ApplicationEventPublisher.class);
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

      EventHubException exception =
          assertThrows(
              EventHubException.class,
              () -> {
                dispatchEngine.dispatch(event, def, 9);
              });

      assertEquals(EventHubErrorCode.EVENT_CHAIN_TOO_DEEP, exception.getErrorCode());
    }

    @Test
    @DisplayName("Exception message should include depth info")
    void exceptionMessageShouldIncludeDepthInfo() {

      var springPublisher = mock(ApplicationEventPublisher.class);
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

      EventHubException exception =
          assertThrows(
              EventHubException.class,
              () -> {
                dispatchEngine.dispatch(event, def, 15);
              });

      assertTrue(
          exception.getMessage().contains("15"),
          "Exception message should include the actual depth value");
    }

    @Test
    @DisplayName("Different maxChainDepth configurations should take effect correctly")
    void differentMaxChainDepthShouldWorkCorrectly() {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 5);

      var event = new TestMulticastEvent("custom-limit");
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
            dispatchEngine.dispatch(event, def, 6);
          });

      assertDoesNotThrow(
          () -> {
            dispatchEngine.dispatch(event, def, 5);
          });
    }
  }

  @Nested
  @DisplayName("Default maxChainDepth=8")
  class DefaultMaxChainDepthTests {

    @Test
    @DisplayName("maxChainDepth should be the provided value when using the four-arg constructor")
    void fourArgConstructorShouldUseProvidedMaxChainDepth() {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("default-limit");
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

      assertThrows(
          EventHubException.class,
          () -> {
            dispatchEngine.dispatch(event, def, 9);
          });
    }

    @Test
    @DisplayName("maxChainDepth should be the provided value when using the five-arg constructor")
    void fiveArgConstructorShouldUseProvidedMaxChainDepth() {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var meterRegistry = new SimpleMeterRegistry();

      var dispatchEngine =
          new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8, meterRegistry);

      var event = new TestMulticastEvent("five-arg-limit");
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

      assertThrows(
          EventHubException.class,
          () -> {
            dispatchEngine.dispatch(event, def, 9);
          });
    }

    @Test
    @DisplayName("maxChainDepth should be the provided value when using the six-arg constructor")
    void sixArgConstructorShouldUseProvidedMaxChainDepth() {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var meterRegistry = new SimpleMeterRegistry();
      var taskExecutor = ForkJoinPool.commonPool();

      var dispatchEngine =
          new DefaultDispatchEngine(
              springPublisher, registry, unicastSelector, 8, meterRegistry, taskExecutor);

      var event = new TestMulticastEvent("six-arg-limit");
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

      assertThrows(
          EventHubException.class,
          () -> {
            dispatchEngine.dispatch(event, def, 9);
          });
    }
  }

  @Nested
  @DisplayName("Normal depth does not throw an exception")
  class NormalDepthTests {

    @Test
    @DisplayName("depth=0 should dispatch normally")
    void depthZeroShouldDispatchNormally() throws NoSuchMethodException {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("zero-depth");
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
            dispatchEngine.dispatch(event, def, 0);
          });

      assertTrue(subscriber.wasCalled(), "depth=0 should dispatch normally");
    }

    @Test
    @DisplayName("depth=1 should dispatch normally")
    void depthOneShouldDispatchNormally() throws NoSuchMethodException {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("one-depth");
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
            dispatchEngine.dispatch(event, def, 1);
          });

      assertTrue(subscriber.wasCalled());
    }

    @Test
    @DisplayName("depth=maxChainDepth should dispatch normally (boundary value)")
    void depthEqualToMaxShouldDispatchNormally() throws NoSuchMethodException {

      var springPublisher = mock(ApplicationEventPublisher.class);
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

      assertTrue(subscriber.wasCalled(), "depth=maxChainDepth should dispatch normally");
    }

    @Test
    @DisplayName("UNICAST events with normal depth should also work")
    void unicastEventWithNormalDepthShouldWork() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      var registration =
          new SubscriberRegistration(subscriber, method, TestUnicastEvent.class, ExecMode.SYNC, 0);
      registry.register(registration);

      when(unicastSelector.select(anyList(), any())).thenReturn(registration);

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestUnicastEvent("unicast-normal");
      var def =
          new DomainEventDef(
              "test.unicast",
              EventScope.IN_PROCESS,
              EventCast.UNICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      assertDoesNotThrow(
          () -> {
            dispatchEngine.dispatch(event, def, 3);
          });

      assertTrue(subscriber.wasCalled());
    }
  }

  static class TestSubscriber {
    private final java.util.concurrent.atomic.AtomicBoolean called =
        new java.util.concurrent.atomic.AtomicBoolean(false);

    @Subscribe(exec = ExecMode.SYNC)
    public void onEvent(Object event) {
      called.set(true);
    }

    boolean wasCalled() {
      return called.get();
    }
  }
}
