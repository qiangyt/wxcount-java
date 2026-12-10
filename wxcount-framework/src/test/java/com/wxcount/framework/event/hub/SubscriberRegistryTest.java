/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import com.wxcount.common.exception.SystemException;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.SmartInitializingSingleton;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("SubscriberRegistry tests")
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
  @DisplayName("SmartInitializingSingleton interface implementation")
  class SmartInitializingSingletonTests {

    @Test
    @DisplayName("Should implement the SmartInitializingSingleton interface")
    void shouldImplementInterface() {
      assertTrue(
          SmartInitializingSingleton.class.isAssignableFrom(SubscriberRegistry.class),
          "SubscriberRegistry should implement the SmartInitializingSingleton interface");
    }

    @Test
    @DisplayName("The afterSingletonsInstantiated method should exist")
    void afterSingletonsInstantiatedShouldExist() throws NoSuchMethodException {
      var method = SubscriberRegistry.class.getDeclaredMethod("afterSingletonsInstantiated");
      assertNotNull(method, "The afterSingletonsInstantiated method should exist");
      assertEquals(void.class, method.getReturnType(), "The return type should be void");
    }
  }

  @Nested
  @DisplayName("@Subscribe method scanning and registration")
  class SubscribeScanningTests {

    @Test
    @DisplayName("Should scan @Subscribe-annotated methods and register them")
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
      assertEquals(1, soleSubs.size(), "SoleEvent should have 1 subscriber");

      List<SubscriberRegistration> multicastSubs = registry.subscribersOf(MulticastEvent.class);
      assertEquals(1, multicastSubs.size(), "MulticastEvent should have 1 subscriber");
    }

    @Test
    @DisplayName("Multiple subscribers of the same event should all be registered")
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
      assertEquals(2, subs.size(), "MulticastEvent should have 2 subscribers");
    }

    @Test
    @DisplayName("Unregistered events should return an empty list")
    void shouldReturnEmptyListForUnregisteredEvent() {
      var registry = new SubscriberRegistry();

      List<SubscriberRegistration> subs = registry.subscribersOf(NoAnnotationEvent.class);
      assertTrue(subs.isEmpty(), "Unregistered events should return an empty list");
    }
  }

  @Nested
  @DisplayName("SOLE strategy validation")
  class SoleStrategyValidationTests {

    @Test
    @DisplayName("SOLE with a single subscriber should pass validation")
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

      assertDoesNotThrow(
          registry::afterSingletonsInstantiated,
          "SOLE with a single subscriber should pass validation");
    }

    @Test
    @DisplayName("SOLE with multiple subscribers should fail fast")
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
              "SOLE with multiple subscribers should throw SystemException");

      assertTrue(
          ex.getMessage().contains("exactly one subscriber"),
          "The error message should state that exactly one subscriber is required: "
              + ex.getMessage());
      assertTrue(
          ex.getMessage().contains("2"),
          "The error message should include the actual subscriber count: " + ex.getMessage());
    }
  }

  @Nested
  @DisplayName("PRIORITY strategy validation")
  class PriorityStrategyValidationTests {

    @Test
    @DisplayName("PRIORITY with different priorities should pass validation")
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

      assertDoesNotThrow(
          registry::afterSingletonsInstantiated,
          "PRIORITY with different priorities should pass validation");
    }

    @Test
    @DisplayName("PRIORITY with duplicate priorities should fail fast")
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
              "PRIORITY with duplicate priorities should throw SystemException");

      assertTrue(
          ex.getMessage().contains("duplicate priority"),
          "The error message should state that there are subscribers with duplicate priority: "
              + ex.getMessage());
    }

    @Test
    @DisplayName("PRIORITY with a single subscriber should pass validation")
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

      assertDoesNotThrow(
          registry::afterSingletonsInstantiated,
          "PRIORITY with a single subscriber should pass validation");
    }
  }

  @Nested
  @DisplayName("MULTICAST strategy exemption")
  class MulticastStrategyExemptionTests {

    @Test
    @DisplayName("MULTICAST strategy should not undergo UNICAST validation")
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

      assertDoesNotThrow(
          registry::afterSingletonsInstantiated,
          "MULTICAST strategy should not undergo UNICAST validation");
    }
  }

  @Nested
  @DisplayName("Handling of events without @DomainEvent")
  class NoAnnotationEventTests {

    static class NoAnnotationSubscriber {
      @Subscribe
      void onNoAnnotationEvent(NoAnnotationEvent evt) {}
    }

    @Test
    @DisplayName("Events without @DomainEvent should not trigger validation")
    void shouldSkipValidationForNoAnnotationEvents() {
      var registry = new SubscriberRegistry();

      registry.setDomainEventDefResolver(key -> null);

      var sub =
          createSubscriberRegistration(
              NoAnnotationSubscriber.class, "onNoAnnotationEvent", NoAnnotationEvent.class);
      registry.register(sub);

      assertDoesNotThrow(
          registry::afterSingletonsInstantiated,
          "Events without @DomainEvent should not trigger validation");
    }
  }

  @Nested
  @DisplayName("scanAndRegister exception paths")
  class ScanAndRegisterExceptionTests {

    @Test
    @DisplayName("ApplicationContext not set -> scanAndRegister throws SystemException")
    void shouldFailFastWhenApplicationContextNotSet() {
      var registry = new SubscriberRegistry();

      SystemException ex =
          assertThrows(
              SystemException.class,
              registry::scanAndRegister,
              "scanAndRegister without ApplicationContext should throw SystemException");

      assertTrue(
          ex.getMessage().contains("ApplicationContext not set"),
          "message should mention ApplicationContext not set: " + ex.getMessage());
    }

    @Test
    @DisplayName(
        "bean whose getBean fails is skipped (getBeanInstance catch -> null), other beans still scanned")
    void shouldSkipBeanWhenGetBeanFails() {
      var registry = new SubscriberRegistry();

      var beanName = "soleSubscriber";
      var failingName = "failingBean";

      org.springframework.context.ApplicationContext ctx =
          mock(org.springframework.context.ApplicationContext.class);
      org.springframework.beans.factory.config.AutowireCapableBeanFactory factory =
          mock(org.springframework.beans.factory.config.AutowireCapableBeanFactory.class);

      when(ctx.getBeanDefinitionNames()).thenReturn(new String[] {failingName, beanName});
      when(ctx.getAutowireCapableBeanFactory()).thenReturn(factory);
      when(ctx.getType(failingName)).thenReturn((Class) SoleSubscriber.class);
      when(ctx.getType(beanName)).thenReturn((Class) SoleSubscriber.class);

      when(factory.getBean(failingName)).thenThrow(new RuntimeException("cannot instantiate"));
      when(factory.getBean(beanName)).thenReturn(new SoleSubscriber());

      registry.setApplicationContext(ctx);
      registry.scanAndRegister();

      assertEquals(
          1,
          registry.subscribersOf(SoleEvent.class).size(),
          "only the retrievable bean should be registered; failing bean skipped");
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
      throw new RuntimeException("Method not found: " + beanClass.getName() + "." + methodName, e);
    }
  }
}
