/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import java.lang.reflect.Method;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EventMetaInjectionTest {

  record TestEvent(String data) {}

  static class SingleParamHandler {
    private TestEvent capturedEvent;

    @Subscribe
    void on(TestEvent event) {
      this.capturedEvent = event;
    }

    TestEvent getCapturedEvent() {
      return capturedEvent;
    }
  }

  static class DoubleParamHandler {
    private TestEvent capturedEvent;
    private EventMeta capturedMeta;

    @Subscribe
    void on(TestEvent event, EventMeta meta) {
      this.capturedEvent = event;
      this.capturedMeta = meta;
    }

    TestEvent getCapturedEvent() {
      return capturedEvent;
    }

    EventMeta getCapturedMeta() {
      return capturedMeta;
    }
  }

  private Method getDoubleParamOnMethod() throws NoSuchMethodException {
    return DoubleParamHandler.class.getDeclaredMethod("on", TestEvent.class, EventMeta.class);
  }

  private Method getSingleParamOnMethod() throws NoSuchMethodException {
    return SingleParamHandler.class.getDeclaredMethod("on", TestEvent.class);
  }

  @Test
  @DisplayName(
      "EventMeta is injected by the hub when the handler declares it as the second parameter")
  void shouldInjectEventMetaWhenHandlerDeclaresSecondParameter() throws Exception {

    var handler = new DoubleParamHandler();
    var event = new TestEvent("test-data");
    var method = getDoubleParamOnMethod();
    var registration =
        new SubscriberRegistration(handler, method, TestEvent.class, ExecMode.SYNC, 0);

    registration.invoke(event, createDefaultDef());

    assertNotNull(handler.getCapturedMeta(), "EventMeta should be injected");
    assertEquals(event, handler.getCapturedEvent(), "The event object should be passed correctly");
  }

  @Test
  @DisplayName("EventMeta contains the correct event key")
  void shouldContainCorrectKey() throws Exception {

    var handler = new DoubleParamHandler();
    var event = new TestEvent("test-data");
    var method = getDoubleParamOnMethod();

    var def =
        new DomainEventDef(
            "test.event",
            EventScope.IN_PROCESS,
            EventCast.MULTICAST,
            UnicastStrategy.SOLE,
            false,
            true);

    var registration =
        new SubscriberRegistration(handler, method, TestEvent.class, ExecMode.SYNC, 0);

    registration.invoke(event, def);

    EventMeta meta = handler.getCapturedMeta();
    assertNotNull(meta, "EventMeta should not be null");
    assertEquals("test.event", meta.getKey(), "EventMeta should contain the event key");
  }

  @Test
  @DisplayName("EventMeta contains the correct timestamp")
  void shouldContainCorrectTimestamp() throws Exception {

    var handler = new DoubleParamHandler();
    var event = new TestEvent("test-data");
    var method = getDoubleParamOnMethod();
    var def =
        new DomainEventDef(
            "test.event",
            EventScope.IN_PROCESS,
            EventCast.MULTICAST,
            UnicastStrategy.SOLE,
            false,
            true);
    var registration =
        new SubscriberRegistration(handler, method, TestEvent.class, ExecMode.SYNC, 0);

    long beforeInvoke = System.currentTimeMillis();
    registration.invoke(event, def);
    long afterInvoke = System.currentTimeMillis();

    EventMeta meta = handler.getCapturedMeta();
    assertNotNull(meta, "EventMeta should not be null");
    assertTrue(
        meta.getTimestamp() >= beforeInvoke,
        "The timestamp should be greater than or equal to the time before the invocation");
    assertTrue(
        meta.getTimestamp() <= afterInvoke,
        "The timestamp should be less than or equal to the time after the invocation");
  }

  @Test
  @DisplayName("EventMeta contains the correct sourceInstanceId")
  void shouldContainCorrectSourceInstanceId() throws Exception {

    var handler = new DoubleParamHandler();
    var event = new TestEvent("test-data");
    var method = getDoubleParamOnMethod();
    var def =
        new DomainEventDef(
            "test.event",
            EventScope.IN_PROCESS,
            EventCast.MULTICAST,
            UnicastStrategy.SOLE,
            false,
            true);
    var registration =
        new SubscriberRegistration(handler, method, TestEvent.class, ExecMode.SYNC, 0);

    registration.invoke(event, def);

    EventMeta meta = handler.getCapturedMeta();
    assertNotNull(meta, "EventMeta should not be null");
    assertNotNull(meta.getSourceInstanceId(), "sourceInstanceId should not be null");
    assertFalse(
        meta.getSourceInstanceId().isEmpty(), "sourceInstanceId should not be an empty string");
  }

  @Test
  @DisplayName("EventMeta contains the correct chainDepth")
  void shouldContainCorrectChainDepth() throws Exception {

    var handler = new DoubleParamHandler();
    var event = new TestEvent("test-data");
    var method = getDoubleParamOnMethod();
    var def =
        new DomainEventDef(
            "test.event",
            EventScope.IN_PROCESS,
            EventCast.MULTICAST,
            UnicastStrategy.SOLE,
            false,
            true);
    var registration =
        new SubscriberRegistration(handler, method, TestEvent.class, ExecMode.SYNC, 0);

    registration.invoke(event, def, 3);

    EventMeta meta = handler.getCapturedMeta();
    assertNotNull(meta, "EventMeta should not be null");
    assertEquals(3, meta.getChainDepth(), "EventMeta should contain the correct chain depth");
  }

  @Test
  @DisplayName("Handlers without a second parameter do not get EventMeta injected")
  void shouldNotInjectEventMetaForSingleParameterHandler() throws Exception {

    var handler = new SingleParamHandler();
    var event = new TestEvent("test-data");
    var method = getSingleParamOnMethod();
    var registration =
        new SubscriberRegistration(handler, method, TestEvent.class, ExecMode.SYNC, 0);

    assertDoesNotThrow(
        () -> registration.invoke(event, createDefaultDef()),
        "A single-parameter handler should be invoked normally");
    assertEquals(event, handler.getCapturedEvent(), "The event object should be passed correctly");
  }

  private DomainEventDef createDefaultDef() {
    return DomainEventDef.defaultFor(TestEvent.class);
  }

  @Test
  @DisplayName("The EventMeta constructor accepts all required parameters")
  void shouldAcceptAllParametersInConstructor() {

    String key = "user.registered";
    long timestamp = System.currentTimeMillis();
    String sourceInstanceId = "instance-001";
    int chainDepth = 5;

    EventMeta meta = new EventMeta(key, timestamp, sourceInstanceId, chainDepth);

    assertEquals(key, meta.getKey());
    assertEquals(timestamp, meta.getTimestamp());
    assertEquals(sourceInstanceId, meta.getSourceInstanceId());
    assertEquals(chainDepth, meta.getChainDepth());
  }
}
