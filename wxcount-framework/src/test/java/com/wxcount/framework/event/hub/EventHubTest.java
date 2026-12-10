/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("EventHub interface and DefaultEventHub tests")
class EventHubTest {

  @Nested
  @DisplayName("EventHub interface definition")
  class EventHubInterfaceTests {

    @Test
    @DisplayName("EventHub should be an interface type")
    void shouldBeInterface() {
      assertTrue(
          java.lang.reflect.Modifier.isInterface(EventHub.class.getModifiers()),
          "EventHub should be an interface");
    }

    @Test
    @DisplayName("EventHub should declare the publish method")
    void shouldDeclarePublishMethod() throws NoSuchMethodException {
      var method = EventHub.class.getMethod("publish", Object.class);
      assertNotNull(method, "EventHub should declare the publish method");
    }

    @Test
    @DisplayName("The publish method return type should be void")
    void publishShouldReturnVoid() throws NoSuchMethodException {
      var method = EventHub.class.getMethod("publish", Object.class);
      assertEquals(void.class, method.getReturnType(), "The publish method should return void");
    }

    @Test
    @DisplayName("The publish method parameter should be of type Object")
    void publishShouldAcceptObjectParameter() throws NoSuchMethodException {
      var method = EventHub.class.getMethod("publish", Object.class);
      Class<?>[] paramTypes = method.getParameterTypes();
      assertEquals(1, paramTypes.length, "The publish method should have 1 parameter");
      assertEquals(Object.class, paramTypes[0], "The parameter type should be Object");
    }
  }

  @Nested
  @DisplayName("DefaultEventHub implementation")
  class DefaultEventHubTests {

    @Test
    @DisplayName("DefaultEventHub should be instantiable")
    void shouldBeInstantiable() {

      var dispatchEngine = mock(DispatchEngine.class);

      var eventHub = new DefaultEventHub(dispatchEngine);

      assertNotNull(eventHub, "DefaultEventHub should be instantiable");
    }

    @Test
    @DisplayName("DefaultEventHub should implement the EventHub interface")
    void shouldImplementEventHubInterface() {
      var dispatchEngine = mock(DispatchEngine.class);
      var eventHub = new DefaultEventHub(dispatchEngine);

      assertTrue(
          eventHub instanceof EventHub, "DefaultEventHub should implement the EventHub interface");
    }

    @Test
    @DisplayName("publish should call DispatchEngine.publishWithAfterCommit (afterCommit=true)")
    void publishShouldCallDispatchEnginePublishWithAfterCommit() {

      var dispatchEngine = mock(DispatchEngine.class);
      var eventHub = new DefaultEventHub(dispatchEngine);
      var testEvent = new TestEvent("test-data");

      eventHub.publish(testEvent);

      verify(dispatchEngine, times(1)).publishWithAfterCommit(eq(testEvent), any());
    }

    @Test
    @DisplayName("publish should pass the correct event object")
    void publishShouldPassCorrectEvent() {

      var dispatchEngine = mock(DispatchEngine.class);
      var eventHub = new DefaultEventHub(dispatchEngine);
      var event1 = new TestEvent("event-1");
      var event2 = new TestEvent("event-2");

      eventHub.publish(event1);
      eventHub.publish(event2);

      ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
      verify(dispatchEngine, times(2)).publishWithAfterCommit(eventCaptor.capture(), any());

      var capturedEvents = eventCaptor.getAllValues();
      assertEquals(2, capturedEvents.size());
      assertSame(event1, capturedEvents.get(0));
      assertSame(event2, capturedEvents.get(1));
    }

    @Test
    @DisplayName("publish should not throw an exception (normal flow)")
    void publishShouldNotThrowOnNormalFlow() {

      var dispatchEngine = mock(DispatchEngine.class);
      var eventHub = new DefaultEventHub(dispatchEngine);
      var testEvent = new TestEvent("test-data");

      assertDoesNotThrow(
          () -> eventHub.publish(testEvent),
          "publish should not throw an exception in the normal flow");
    }
  }

  record TestEvent(String data) {}
}
