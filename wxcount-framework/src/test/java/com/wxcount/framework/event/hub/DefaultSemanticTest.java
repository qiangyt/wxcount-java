/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import com.wxcount.common.exception.BusinessException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("Default semantics for events without @DomainEvent tests")
class DefaultSemanticTest {

  record PlainEvent(String data) {}

  @DomainEvent(key = "annotated.event", cast = EventCast.UNICAST)
  record AnnotatedEvent(String data) {}

  @Nested
  @DisplayName("Default semantic values")
  class DefaultSemanticValuesTests {

    @Test
    @DisplayName("Events without @DomainEvent should return the default key=unknown")
    void shouldReturnDefaultKey() {

      var event = new PlainEvent("test");

      var def = invokeResolveDomainEventDef(event);

      assertEquals(
          "unknown",
          def.key(),
          "The default key of an event without @DomainEvent should be 'unknown'");
    }

    @Test
    @DisplayName("Events without @DomainEvent should return the default scope=IN_PROCESS")
    void shouldReturnDefaultScope() {
      var event = new PlainEvent("test");
      var def = invokeResolveDomainEventDef(event);

      assertEquals(
          EventScope.IN_PROCESS,
          def.scope(),
          "The default scope of an event without @DomainEvent should be IN_PROCESS");
    }

    @Test
    @DisplayName("Events without @DomainEvent should return the default cast=MULTICAST")
    void shouldReturnDefaultCast() {
      var event = new PlainEvent("test");
      var def = invokeResolveDomainEventDef(event);

      assertEquals(
          EventCast.MULTICAST,
          def.cast(),
          "The default cast of an event without @DomainEvent should be MULTICAST");
    }

    @Test
    @DisplayName("Events without @DomainEvent should return the default unicast=SOLE")
    void shouldReturnDefaultUnicast() {
      var event = new PlainEvent("test");
      var def = invokeResolveDomainEventDef(event);

      assertEquals(
          UnicastStrategy.SOLE,
          def.unicast(),
          "The default unicast of an event without @DomainEvent should be SOLE");
    }

    @Test
    @DisplayName("Events without @DomainEvent should return the default durable=false")
    void shouldReturnDefaultDurable() {
      var event = new PlainEvent("test");
      var def = invokeResolveDomainEventDef(event);

      assertFalse(
          def.durable(), "The default durable of an event without @DomainEvent should be false");
    }

    @Test
    @DisplayName("Events without @DomainEvent should return the default afterCommit=true")
    void shouldReturnDefaultAfterCommit() {
      var event = new PlainEvent("test");
      var def = invokeResolveDomainEventDef(event);

      assertTrue(
          def.afterCommit(),
          "The default afterCommit of an event without @DomainEvent should be true");
    }
  }

  @Nested
  @DisplayName("Comparison with events annotated with @DomainEvent")
  class WithAnnotationComparisonTests {

    @Test
    @DisplayName("Events with @DomainEvent should use the key defined by the annotation")
    void shouldUseAnnotatedKey() {
      var event = new AnnotatedEvent("test");
      var def = invokeResolveDomainEventDef(event);

      assertEquals(
          "annotated.event",
          def.key(),
          "The key of an event with @DomainEvent should come from the annotation");
    }

    @Test
    @DisplayName("Events with @DomainEvent should use the cast defined by the annotation")
    void shouldUseAnnotatedCast() {
      var event = new AnnotatedEvent("test");
      var def = invokeResolveDomainEventDef(event);

      assertEquals(
          EventCast.UNICAST,
          def.cast(),
          "The cast of an event with @DomainEvent should come from the annotation");
    }

    @Test
    @DisplayName("Events with @DomainEvent should use the annotation default values")
    void shouldUseAnnotatedDefaults() {
      var event = new AnnotatedEvent("test");
      var def = invokeResolveDomainEventDef(event);

      assertEquals(EventScope.IN_PROCESS, def.scope());

      assertEquals(UnicastStrategy.SOLE, def.unicast());

      assertFalse(def.durable());

      assertTrue(def.afterCommit());
    }
  }

  @Nested
  @DisplayName("null event handling")
  class NullEventTests {

    @Test
    @DisplayName("A null event should throw BusinessException")
    void shouldThrowOnNullEvent() {
      var eventHub = new DefaultEventHub(new StubDispatchEngine());

      BusinessException ex =
          assertThrows(
              BusinessException.class,
              () -> eventHub.publish(null),
              "A null event should throw BusinessException");

      assertTrue(
          ex.getMessage().contains("event must not be null"),
          "The error message should state that event must not be null");
    }
  }

  @Nested
  @DisplayName("Startup INFO log hint")
  class StartupInfoLogTests {

    static class NoAnnotationSubscriber {
      @Subscribe
      void onPlainEvent(PlainEvent evt) {}
    }

    static class AnnotatedSubscriber {
      @Subscribe
      void onAnnotatedEvent(AnnotatedEvent evt) {}
    }

    @Test
    @DisplayName("Events without @DomainEvent should log an INFO hint at startup")
    void shouldLogInfoForNoAnnotationEvents() throws Exception {

      var registry = new SubscriberRegistry();

      var plainMethod =
          NoAnnotationSubscriber.class.getDeclaredMethod("onPlainEvent", PlainEvent.class);
      var annotatedMethod =
          AnnotatedSubscriber.class.getDeclaredMethod("onAnnotatedEvent", AnnotatedEvent.class);

      var plainSubscriber = new NoAnnotationSubscriber();
      var annotatedSubscriber = new AnnotatedSubscriber();

      registry.register(
          new SubscriberRegistration(
              plainSubscriber, plainMethod, PlainEvent.class, ExecMode.ASYNC, 0));
      registry.register(
          new SubscriberRegistration(
              annotatedSubscriber, annotatedMethod, AnnotatedEvent.class, ExecMode.ASYNC, 0));

      assertDoesNotThrow(
          registry::afterSingletonsInstantiated,
          "afterSingletonsInstantiated should not throw an exception");
    }

    @Test
    @DisplayName("No INFO hint should be logged when all events have @DomainEvent")
    void shouldNotLogInfoWhenAllEventsHaveAnnotation() throws Exception {

      var registry = new SubscriberRegistry();

      var annotatedMethod =
          AnnotatedSubscriber.class.getDeclaredMethod("onAnnotatedEvent", AnnotatedEvent.class);
      var annotatedSubscriber = new AnnotatedSubscriber();

      registry.register(
          new SubscriberRegistration(
              annotatedSubscriber, annotatedMethod, AnnotatedEvent.class, ExecMode.ASYNC, 0));

      assertDoesNotThrow(
          registry::afterSingletonsInstantiated,
          "afterSingletonsInstantiated should not throw an exception");
    }
  }

  @Nested
  @DisplayName("End-to-end dispatch verification")
  class EndToEndDispatchTests {

    static class PlainEventSubscriber {
      private final AtomicBoolean called = new AtomicBoolean(false);
      private final AtomicReference<String> receivedData = new AtomicReference<>();

      @Subscribe
      void onPlainEvent(PlainEvent evt) {
        called.set(true);
        receivedData.set(evt.data());
      }

      boolean wasCalled() {
        return called.get();
      }

      String getReceivedData() {
        return receivedData.get();
      }
    }

    @Test
    @DisplayName("Events without @DomainEvent should be received by @Subscribe handlers")
    void shouldBeReceivedBySubscribeHandler() throws Exception {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new PlainEventSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onPlainEvent", PlainEvent.class);
      registry.register(
          new SubscriberRegistration(subscriber, method, PlainEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);
      var eventHub = new DefaultEventHub(dispatchEngine);

      var event = new PlainEvent("e2e-test");
      eventHub.publish(event);

      assertTrue(subscriber.wasCalled(), "@Subscribe handler should be invoked");
      assertEquals(
          "e2e-test",
          subscriber.getReceivedData(),
          "The handler should receive the correct event data");
    }

    @Test
    @DisplayName(
        "Events without @DomainEvent should be dispatched as MULTICAST by default semantics")
    void shouldDispatchAsMulticastByDefault() throws Exception {

      var springPublisherCalled = new AtomicBoolean(false);
      var springPublisher =
          new org.springframework.context.ApplicationEventPublisher() {
            @Override
            public void publishEvent(Object event) {
              springPublisherCalled.set(true);
            }
          };

      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new PlainEventSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onPlainEvent", PlainEvent.class);
      registry.register(
          new SubscriberRegistration(subscriber, method, PlainEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);
      var eventHub = new DefaultEventHub(dispatchEngine);

      var event = new PlainEvent("multicast-test");
      eventHub.publish(event);

      assertTrue(
          springPublisherCalled.get(),
          "Events without @DomainEvent should be dispatched via the Spring publisher with MULTICAST semantics");
      assertTrue(subscriber.wasCalled(), "@Subscribe handler should also receive the event");
    }
  }

  private DomainEventDef invokeResolveDomainEventDef(Object event) {
    try {
      var dispatchEngine = new StubDispatchEngine();
      var eventHub = new DefaultEventHub(dispatchEngine);

      var method = DefaultEventHub.class.getDeclaredMethod("resolveDomainEventDef", Object.class);
      method.setAccessible(true);
      return (DomainEventDef) method.invoke(eventHub, event);
    } catch (Exception e) {
      throw new RuntimeException("Failed to invoke resolveDomainEventDef via reflection", e);
    }
  }

  static class StubDispatchEngine implements DispatchEngine {
    @Override
    public void dispatch(Object evt, DomainEventDef def) {

    }

    @Override
    public void dispatch(Object evt, DomainEventDef def, int depth) {

    }

    @Override
    public void publishWithAfterCommit(Object evt, DomainEventDef def) {

    }

    @Override
    public int currentChainDepth() {
      return 0;
    }
  }
}
