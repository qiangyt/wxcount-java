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
  @DisplayName("handler 声明第二参数 EventMeta 时由 hub 注入")
  void shouldInjectEventMetaWhenHandlerDeclaresSecondParameter() throws Exception {

    var handler = new DoubleParamHandler();
    var event = new TestEvent("test-data");
    var method = getDoubleParamOnMethod();
    var registration =
        new SubscriberRegistration(handler, method, TestEvent.class, ExecMode.SYNC, 0);

    registration.invoke(event, createDefaultDef());

    assertNotNull(handler.getCapturedMeta(), "EventMeta 应被注入");
    assertEquals(event, handler.getCapturedEvent(), "事件对象应正确传递");
  }

  @Test
  @DisplayName("EventMeta 包含正确的事件 key")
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
    assertNotNull(meta, "EventMeta 不应为 null");
    assertEquals("test.event", meta.getKey(), "EventMeta 应包含事件 key");
  }

  @Test
  @DisplayName("EventMeta 包含正确的时间戳")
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
    assertNotNull(meta, "EventMeta 不应为 null");
    assertTrue(meta.getTimestamp() >= beforeInvoke, "时间戳应大于等于调用前的时间");
    assertTrue(meta.getTimestamp() <= afterInvoke, "时间戳应小于等于调用后的时间");
  }

  @Test
  @DisplayName("EventMeta 包含正确的 sourceInstanceId")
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
    assertNotNull(meta, "EventMeta 不应为 null");
    assertNotNull(meta.getSourceInstanceId(), "sourceInstanceId 不应为 null");
    assertFalse(meta.getSourceInstanceId().isEmpty(), "sourceInstanceId 不应为空字符串");
  }

  @Test
  @DisplayName("EventMeta 包含正确的 chainDepth")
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
    assertNotNull(meta, "EventMeta 不应为 null");
    assertEquals(3, meta.getChainDepth(), "EventMeta 应包含正确的链深度");
  }

  @Test
  @DisplayName("无第二参数的 handler 不注入 EventMeta")
  void shouldNotInjectEventMetaForSingleParameterHandler() throws Exception {

    var handler = new SingleParamHandler();
    var event = new TestEvent("test-data");
    var method = getSingleParamOnMethod();
    var registration =
        new SubscriberRegistration(handler, method, TestEvent.class, ExecMode.SYNC, 0);

    assertDoesNotThrow(() -> registration.invoke(event, createDefaultDef()), "单参数 handler 应正常调用");
    assertEquals(event, handler.getCapturedEvent(), "事件对象应正确传递");
  }

  private DomainEventDef createDefaultDef() {
    return DomainEventDef.defaultFor(TestEvent.class);
  }

  @Test
  @DisplayName("EventMeta 构造函数接受所有必要参数")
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
