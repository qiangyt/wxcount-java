package com.wxcount.framework.event.hub;

import com.wxcount.common.exception.SystemException;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.SmartInitializingSingleton;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("SubscriberRegistry 测试")
class SubscriberRegistryTest {

  @DomainEvent(key = "sole.event", unicast = UnicastStrategy.SOLE)
  static class SoleEvent {}

  @DomainEvent(key = "priority.event", unicast = UnicastStrategy.PRIORITY)
  static class PriorityEvent {}

  @DomainEvent(key = "multicast.event")
  static class MulticastEvent {}

  static class NoAnnotationEvent {}

  static class SoleSubscriber {
    @Subscribe
    void onSoleEvent(SoleEvent evt) {}
  }

  static class SoleSubscriberA {
    @Subscribe
    void onSoleEvent(SoleEvent evt) {}
  }

  static class SoleSubscriberB {
    @Subscribe
    void onSoleEvent(SoleEvent evt) {}
  }

  static class PriorityHighSubscriber {
    @Subscribe(priority = 10)
    void onPriorityEvent(PriorityEvent evt) {}
  }

  static class PriorityLowSubscriber {
    @Subscribe(priority = 5)
    void onPriorityEvent(PriorityEvent evt) {}
  }

  static class PrioritySameSubscriberA {
    @Subscribe(priority = 5)
    void onPriorityEvent(PriorityEvent evt) {}
  }

  static class PrioritySameSubscriberB {
    @Subscribe(priority = 5)
    void onPriorityEvent(PriorityEvent evt) {}
  }

  static class MulticastSubscriberA {
    @Subscribe
    void onMulticastEvent(MulticastEvent evt) {}
  }

  static class MulticastSubscriberB {
    @Subscribe
    void onMulticastEvent(MulticastEvent evt) {}
  }

  static class NonSubscriber {
    void regularMethod() {}
  }

  @Nested
  @DisplayName("SmartInitializingSingleton 接口实现")
  class SmartInitializingSingletonTests {

    @Test
    @DisplayName("应实现 SmartInitializingSingleton 接口")
    void shouldImplementInterface() {
      assertTrue(
          SmartInitializingSingleton.class.isAssignableFrom(SubscriberRegistry.class),
          "SubscriberRegistry 应实现 SmartInitializingSingleton 接口");
    }

    @Test
    @DisplayName("afterSingletonsInstantiated 方法应存在")
    void afterSingletonsInstantiatedShouldExist() throws NoSuchMethodException {
      var method = SubscriberRegistry.class.getDeclaredMethod("afterSingletonsInstantiated");
      assertNotNull(method, "afterSingletonsInstantiated 方法应存在");
      assertEquals(void.class, method.getReturnType(), "返回类型应为 void");
    }
  }

  @Nested
  @DisplayName("@Subscribe 方法扫描注册")
  class SubscribeScanningTests {

    @Test
    @DisplayName("应能扫描 @Subscribe 注解方法并注册")
    void shouldScanAndRegisterSubscribers() {

      var registry = new SubscriberRegistry();

      var subscriber1 =
          createSubscriberRegistration(SoleSubscriber.class, "onSoleEvent", SoleEvent.class);
      var subscriber2 =
          createSubscriberRegistration(
              MulticastSubscriberA.class, "onMulticastEvent", MulticastEvent.class);

      registry.register(subscriber1);
      registry.register(subscriber2);

      List<SubscriberRegistration> soleSubs = registry.subscribersOf(SoleEvent.class);
      assertEquals(1, soleSubs.size(), "SoleEvent 应有 1 个订阅者");

      List<SubscriberRegistration> multicastSubs = registry.subscribersOf(MulticastEvent.class);
      assertEquals(1, multicastSubs.size(), "MulticastEvent 应有 1 个订阅者");
    }

    @Test
    @DisplayName("同一事件多个订阅者应全部注册")
    void shouldRegisterMultipleSubscribersForSameEvent() {
      var registry = new SubscriberRegistry();

      var sub1 =
          createSubscriberRegistration(
              MulticastSubscriberA.class, "onMulticastEvent", MulticastEvent.class);
      var sub2 =
          createSubscriberRegistration(
              MulticastSubscriberB.class, "onMulticastEvent", MulticastEvent.class);

      registry.register(sub1);
      registry.register(sub2);

      List<SubscriberRegistration> subs = registry.subscribersOf(MulticastEvent.class);
      assertEquals(2, subs.size(), "MulticastEvent 应有 2 个订阅者");
    }

    @Test
    @DisplayName("未注册的事件应返回空列表")
    void shouldReturnEmptyListForUnregisteredEvent() {
      var registry = new SubscriberRegistry();

      List<SubscriberRegistration> subs = registry.subscribersOf(NoAnnotationEvent.class);
      assertTrue(subs.isEmpty(), "未注册的事件应返回空列表");
    }
  }

  @Nested
  @DisplayName("SOLE 策略校验")
  class SoleStrategyValidationTests {

    @Test
    @DisplayName("SOLE 单订阅者应通过校验")
    void shouldPassWithSingleSubscriber() {
      var registry = new SubscriberRegistry();

      var def =
          new DomainEventDef(
              "sole.event",
              EventScope.IN_PROCESS,
              EventCast.UNICAST,
              UnicastStrategy.SOLE,
              false,
              true);
      registry.setDomainEventDefResolver(key -> def);

      var subscriber =
          createSubscriberRegistration(SoleSubscriber.class, "onSoleEvent", SoleEvent.class);
      registry.register(subscriber);

      assertDoesNotThrow(registry::afterSingletonsInstantiated, "SOLE 单订阅者应通过校验");
    }

    @Test
    @DisplayName("SOLE 多订阅者应 fail-fast")
    void shouldFailFastWithMultipleSubscribers() {
      var registry = new SubscriberRegistry();

      var def =
          new DomainEventDef(
              "sole.event",
              EventScope.IN_PROCESS,
              EventCast.UNICAST,
              UnicastStrategy.SOLE,
              false,
              true);
      registry.setDomainEventDefResolver(key -> def);

      var sub1 =
          createSubscriberRegistration(SoleSubscriberA.class, "onSoleEvent", SoleEvent.class);
      var sub2 =
          createSubscriberRegistration(SoleSubscriberB.class, "onSoleEvent", SoleEvent.class);

      registry.register(sub1);
      registry.register(sub2);

      SystemException ex =
          assertThrows(
              SystemException.class,
              registry::afterSingletonsInstantiated,
              "SOLE 多订阅者应抛 SystemException");

      assertTrue(ex.getMessage().contains("恰好一个订阅者"), "错误消息应说明要求恰好一个订阅者: " + ex.getMessage());
      assertTrue(ex.getMessage().contains("2"), "错误消息应包含实际订阅者数量: " + ex.getMessage());
    }
  }

  @Nested
  @DisplayName("PRIORITY 策略校验")
  class PriorityStrategyValidationTests {

    @Test
    @DisplayName("PRIORITY 不同优先级应通过校验")
    void shouldPassWithDifferentPriorities() {
      var registry = new SubscriberRegistry();

      var def =
          new DomainEventDef(
              "priority.event",
              EventScope.IN_PROCESS,
              EventCast.UNICAST,
              UnicastStrategy.PRIORITY,
              false,
              true);
      registry.setDomainEventDefResolver(key -> def);

      var highSub =
          createSubscriberRegistration(
              PriorityHighSubscriber.class, "onPriorityEvent", PriorityEvent.class, 10);
      var lowSub =
          createSubscriberRegistration(
              PriorityLowSubscriber.class, "onPriorityEvent", PriorityEvent.class, 5);

      registry.register(highSub);
      registry.register(lowSub);

      assertDoesNotThrow(registry::afterSingletonsInstantiated, "PRIORITY 不同优先级应通过校验");
    }

    @Test
    @DisplayName("PRIORITY 同优先级应 fail-fast")
    void shouldFailFastWithSamePriority() {
      var registry = new SubscriberRegistry();

      var def =
          new DomainEventDef(
              "priority.event",
              EventScope.IN_PROCESS,
              EventCast.UNICAST,
              UnicastStrategy.PRIORITY,
              false,
              true);
      registry.setDomainEventDefResolver(key -> def);

      var sub1 =
          createSubscriberRegistration(
              PrioritySameSubscriberA.class, "onPriorityEvent", PriorityEvent.class, 5);
      var sub2 =
          createSubscriberRegistration(
              PrioritySameSubscriberB.class, "onPriorityEvent", PriorityEvent.class, 5);

      registry.register(sub1);
      registry.register(sub2);

      SystemException ex =
          assertThrows(
              SystemException.class,
              registry::afterSingletonsInstantiated,
              "PRIORITY 同优先级应抛 SystemException");

      assertTrue(ex.getMessage().contains("同优先级"), "错误消息应说明存在同优先级订阅者: " + ex.getMessage());
    }

    @Test
    @DisplayName("PRIORITY 单个订阅者应通过校验")
    void shouldPassWithSingleSubscriber() {
      var registry = new SubscriberRegistry();

      var def =
          new DomainEventDef(
              "priority.event",
              EventScope.IN_PROCESS,
              EventCast.UNICAST,
              UnicastStrategy.PRIORITY,
              false,
              true);
      registry.setDomainEventDefResolver(key -> def);

      var sub =
          createSubscriberRegistration(
              PriorityHighSubscriber.class, "onPriorityEvent", PriorityEvent.class, 10);

      registry.register(sub);

      assertDoesNotThrow(registry::afterSingletonsInstantiated, "PRIORITY 单个订阅者应通过校验");
    }
  }

  @Nested
  @DisplayName("MULTICAST 策略豁免")
  class MulticastStrategyExemptionTests {

    @Test
    @DisplayName("MULTICAST 策略不应进行 UNICAST 校验")
    void shouldNotValidateMulticastEvents() {
      var registry = new SubscriberRegistry();

      var def =
          new DomainEventDef(
              "multicast.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);
      registry.setDomainEventDefResolver(key -> def);

      var sub1 =
          createSubscriberRegistration(
              MulticastSubscriberA.class, "onMulticastEvent", MulticastEvent.class);
      var sub2 =
          createSubscriberRegistration(
              MulticastSubscriberB.class, "onMulticastEvent", MulticastEvent.class);

      registry.register(sub1);
      registry.register(sub2);

      assertDoesNotThrow(registry::afterSingletonsInstantiated, "MULTICAST 策略不应进行 UNICAST 校验");
    }
  }

  @Nested
  @DisplayName("无 @DomainEvent 事件处理")
  class NoAnnotationEventTests {

    static class NoAnnotationSubscriber {
      @Subscribe
      void onNoAnnotationEvent(NoAnnotationEvent evt) {}
    }

    @Test
    @DisplayName("无 @DomainEvent 事件不应触发校验")
    void shouldSkipValidationForNoAnnotationEvents() {
      var registry = new SubscriberRegistry();

      registry.setDomainEventDefResolver(key -> null);

      var sub =
          createSubscriberRegistration(
              NoAnnotationSubscriber.class, "onNoAnnotationEvent", NoAnnotationEvent.class);
      registry.register(sub);

      assertDoesNotThrow(registry::afterSingletonsInstantiated, "无 @DomainEvent 事件不应触发校验");
    }
  }

  private SubscriberRegistration createSubscriberRegistration(
      Class<?> beanClass, String methodName, Class<?> eventType) {
    return createSubscriberRegistration(beanClass, methodName, eventType, 0);
  }

  private SubscriberRegistration createSubscriberRegistration(
      Class<?> beanClass, String methodName, Class<?> eventType, int priority) {
    try {
      var method = beanClass.getDeclaredMethod(methodName, eventType);
      var annotation = method.getAnnotation(Subscribe.class);
      var execMode = annotation != null ? annotation.exec() : ExecMode.ASYNC;
      int prio = annotation != null ? annotation.priority() : priority;

      return new SubscriberRegistration(beanClass, method, eventType, execMode, prio);
    } catch (NoSuchMethodException e) {
      throw new RuntimeException("无法找到方法: " + beanClass.getName() + "." + methodName, e);
    }
  }
}
