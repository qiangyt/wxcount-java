package com.wxcount.framework.event.hub;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("EventHub 接口和 DefaultEventHub 测试")
class EventHubTest {

  @Nested
  @DisplayName("EventHub 接口定义")
  class EventHubInterfaceTests {

    @Test
    @DisplayName("EventHub 应为接口类型")
    void shouldBeInterface() {
      assertTrue(
          java.lang.reflect.Modifier.isInterface(EventHub.class.getModifiers()), "EventHub 应为接口");
    }

    @Test
    @DisplayName("EventHub 应声明 publish 方法")
    void shouldDeclarePublishMethod() throws NoSuchMethodException {
      var method = EventHub.class.getMethod("publish", Object.class);
      assertNotNull(method, "EventHub 应声明 publish 方法");
    }

    @Test
    @DisplayName("publish 方法返回类型应为 void")
    void publishShouldReturnVoid() throws NoSuchMethodException {
      var method = EventHub.class.getMethod("publish", Object.class);
      assertEquals(void.class, method.getReturnType(), "publish 方法应返回 void");
    }

    @Test
    @DisplayName("publish 方法参数应为 Object 类型")
    void publishShouldAcceptObjectParameter() throws NoSuchMethodException {
      var method = EventHub.class.getMethod("publish", Object.class);
      Class<?>[] paramTypes = method.getParameterTypes();
      assertEquals(1, paramTypes.length, "publish 方法应有 1 个参数");
      assertEquals(Object.class, paramTypes[0], "参数类型应为 Object");
    }
  }

  @Nested
  @DisplayName("DefaultEventHub 实现")
  class DefaultEventHubTests {

    @Test
    @DisplayName("DefaultEventHub 应可实例化")
    void shouldBeInstantiable() {

      var dispatchEngine = mock(DispatchEngine.class);

      var eventHub = new DefaultEventHub(dispatchEngine);

      assertNotNull(eventHub, "DefaultEventHub 应可实例化");
    }

    @Test
    @DisplayName("DefaultEventHub 应实现 EventHub 接口")
    void shouldImplementEventHubInterface() {
      var dispatchEngine = mock(DispatchEngine.class);
      var eventHub = new DefaultEventHub(dispatchEngine);

      assertTrue(eventHub instanceof EventHub, "DefaultEventHub 应实现 EventHub 接口");
    }

    @Test
    @DisplayName("publish 应调用 DispatchEngine.publishWithAfterCommit（afterCommit=true）")
    void publishShouldCallDispatchEnginePublishWithAfterCommit() {

      var dispatchEngine = mock(DispatchEngine.class);
      var eventHub = new DefaultEventHub(dispatchEngine);
      var testEvent = new TestEvent("test-data");

      eventHub.publish(testEvent);

      verify(dispatchEngine, times(1)).publishWithAfterCommit(eq(testEvent), any());
    }

    @Test
    @DisplayName("publish 应传递正确的事件对象")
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
    @DisplayName("publish 不应抛出异常（正常流程）")
    void publishShouldNotThrowOnNormalFlow() {

      var dispatchEngine = mock(DispatchEngine.class);
      var eventHub = new DefaultEventHub(dispatchEngine);
      var testEvent = new TestEvent("test-data");

      assertDoesNotThrow(() -> eventHub.publish(testEvent), "publish 在正常流程下不应抛出异常");
    }
  }

  record TestEvent(String data) {}
}
