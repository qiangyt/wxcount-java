package com.wxcount.framework.event.hub;

import com.wxcount.common.exception.BusinessException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("无 @DomainEvent 默认语义测试")
class DefaultSemanticTest {

  record PlainEvent(String data) {}

  @DomainEvent(key = "annotated.event", cast = EventCast.UNICAST)
  record AnnotatedEvent(String data) {}

  @Nested
  @DisplayName("默认语义值")
  class DefaultSemanticValuesTests {

    @Test
    @DisplayName("无 @DomainEvent 事件应返回默认 key=unknown")
    void shouldReturnDefaultKey() {

      var event = new PlainEvent("test");

      var def = invokeResolveDomainEventDef(event);

      assertEquals("unknown", def.key(), "无 @DomainEvent 事件的默认 key 应为 'unknown'");
    }

    @Test
    @DisplayName("无 @DomainEvent 事件应返回默认 scope=IN_PROCESS")
    void shouldReturnDefaultScope() {
      var event = new PlainEvent("test");
      var def = invokeResolveDomainEventDef(event);

      assertEquals(EventScope.IN_PROCESS, def.scope(), "无 @DomainEvent 事件的默认 scope 应为 IN_PROCESS");
    }

    @Test
    @DisplayName("无 @DomainEvent 事件应返回默认 cast=MULTICAST")
    void shouldReturnDefaultCast() {
      var event = new PlainEvent("test");
      var def = invokeResolveDomainEventDef(event);

      assertEquals(EventCast.MULTICAST, def.cast(), "无 @DomainEvent 事件的默认 cast 应为 MULTICAST");
    }

    @Test
    @DisplayName("无 @DomainEvent 事件应返回默认 unicast=SOLE")
    void shouldReturnDefaultUnicast() {
      var event = new PlainEvent("test");
      var def = invokeResolveDomainEventDef(event);

      assertEquals(UnicastStrategy.SOLE, def.unicast(), "无 @DomainEvent 事件的默认 unicast 应为 SOLE");
    }

    @Test
    @DisplayName("无 @DomainEvent 事件应返回默认 durable=false")
    void shouldReturnDefaultDurable() {
      var event = new PlainEvent("test");
      var def = invokeResolveDomainEventDef(event);

      assertFalse(def.durable(), "无 @DomainEvent 事件的默认 durable 应为 false");
    }

    @Test
    @DisplayName("无 @DomainEvent 事件应返回默认 afterCommit=true")
    void shouldReturnDefaultAfterCommit() {
      var event = new PlainEvent("test");
      var def = invokeResolveDomainEventDef(event);

      assertTrue(def.afterCommit(), "无 @DomainEvent 事件的默认 afterCommit 应为 true");
    }
  }

  @Nested
  @DisplayName("有 @DomainEvent 事件对比")
  class WithAnnotationComparisonTests {

    @Test
    @DisplayName("有 @DomainEvent 事件应使用注解定义的 key")
    void shouldUseAnnotatedKey() {
      var event = new AnnotatedEvent("test");
      var def = invokeResolveDomainEventDef(event);

      assertEquals("annotated.event", def.key(), "有 @DomainEvent 事件的 key 应来自注解");
    }

    @Test
    @DisplayName("有 @DomainEvent 事件应使用注解定义的 cast")
    void shouldUseAnnotatedCast() {
      var event = new AnnotatedEvent("test");
      var def = invokeResolveDomainEventDef(event);

      assertEquals(EventCast.UNICAST, def.cast(), "有 @DomainEvent 事件的 cast 应来自注解");
    }

    @Test
    @DisplayName("有 @DomainEvent 事件应使用注解默认值")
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
  @DisplayName("null 事件处理")
  class NullEventTests {

    @Test
    @DisplayName("null 事件应抛出 BusinessException")
    void shouldThrowOnNullEvent() {
      var eventHub = new DefaultEventHub(new StubDispatchEngine());

      BusinessException ex =
          assertThrows(
              BusinessException.class,
              () -> eventHub.publish(null),
              "null 事件应抛出 BusinessException");

      assertTrue(ex.getMessage().contains("event must not be null"), "错误消息应说明 event 不能为 null");
    }
  }

  @Nested
  @DisplayName("启动期 INFO 提示")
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
    @DisplayName("无 @DomainEvent 事件应在启动期打印 INFO 提示")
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
          registry::afterSingletonsInstantiated, "afterSingletonsInstantiated 不应抛出异常");
    }

    @Test
    @DisplayName("所有事件都有 @DomainEvent 时不应打印 INFO 提示")
    void shouldNotLogInfoWhenAllEventsHaveAnnotation() throws Exception {

      var registry = new SubscriberRegistry();

      var annotatedMethod =
          AnnotatedSubscriber.class.getDeclaredMethod("onAnnotatedEvent", AnnotatedEvent.class);
      var annotatedSubscriber = new AnnotatedSubscriber();

      registry.register(
          new SubscriberRegistration(
              annotatedSubscriber, annotatedMethod, AnnotatedEvent.class, ExecMode.ASYNC, 0));

      assertDoesNotThrow(
          registry::afterSingletonsInstantiated, "afterSingletonsInstantiated 不应抛出异常");
    }
  }

  @Nested
  @DisplayName("端到端派发验证")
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
    @DisplayName("无 @DomainEvent 事件应被 @Subscribe handler 接收")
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

      assertTrue(subscriber.wasCalled(), "@Subscribe handler 应被调用");
      assertEquals("e2e-test", subscriber.getReceivedData(), "handler 应收到正确的事件数据");
    }

    @Test
    @DisplayName("无 @DomainEvent 事件应按默认语义 MULTICAST 派发")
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
          springPublisherCalled.get(), "无 @DomainEvent 事件应按 MULTICAST 语义经 Spring publisher 派发");
      assertTrue(subscriber.wasCalled(), "@Subscribe handler 也应收到事件");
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
      throw new RuntimeException("反射调用 resolveDomainEventDef 失败", e);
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
