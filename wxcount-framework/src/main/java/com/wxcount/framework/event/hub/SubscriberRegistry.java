/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import java.lang.reflect.Method;
import java.util.*;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.context.ApplicationContext;

@SuppressWarnings({"PMD.GodClass", "PMD.TooManyMethods"})
@Slf4j
public class SubscriberRegistry implements SmartInitializingSingleton {

  @SuppressWarnings(
      "PMD.UseConcurrentHashMap")
  private Map<Class<?>, List<SubscriberRegistration>> subscribersByEventType =
      new LinkedHashMap<>();

  private Function<String, DomainEventDef> domainEventDefResolver;

  private ApplicationContext applicationContext;

  public void setDomainEventDefResolver(Function<String, DomainEventDef> resolver) {
    this.domainEventDefResolver = resolver;
  }

  public void setApplicationContext(ApplicationContext context) {
    this.applicationContext = context;
  }

  public void register(SubscriberRegistration registration) {
    subscribersByEventType
        .computeIfAbsent(registration.eventType(), k -> new ArrayList<>())
        .add(registration);
  }

  public List<SubscriberRegistration> subscribersOf(Class<?> eventType) {
    return subscribersByEventType.getOrDefault(eventType, List.of());
  }

  public void scanAndRegister() {
    if (applicationContext == null) {
      throw new SystemException(SystemErrorCode.ILLEGAL_STATE, "ApplicationContext not set");
    }

    String[] beanNames = applicationContext.getBeanDefinitionNames();
    AutowireCapableBeanFactory autowireCapableBeanFactory =
        applicationContext.getAutowireCapableBeanFactory();

    for (String beanName : beanNames) {
      Class<?> beanClass = applicationContext.getType(beanName);
      scanBeanMethods(beanClass, beanName, autowireCapableBeanFactory);
    }
  }

  private void scanBeanMethods(
      Class<?> beanClass, String beanName, AutowireCapableBeanFactory autowireCapableBeanFactory) {
    if (isSkippableClass(beanClass)) {
      return;
    }

    Object beanInstance = getBeanInstance(autowireCapableBeanFactory, beanName);
    if (beanInstance == null) {
      return;
    }

    registerSubscriberMethods(beanClass, beanInstance);
  }

  private boolean isSkippableClass(Class<?> beanClass) {
    return beanClass.isInterface() || beanClass.isEnum() || beanClass.isAnnotation();
  }

  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  private Object getBeanInstance(AutowireCapableBeanFactory factory, String beanName) {
    try {
      return factory.getBean(beanName);
    } catch (RuntimeException e) {

      if (log.isDebugEnabled()) {
        log.debug("skip bean {}: getBean failed: {}", beanName, e.getMessage());
      }
      return null;
    }
  }

  private void registerSubscriberMethods(Class<?> beanClass, Object beanInstance) {
    for (Method method : beanClass.getDeclaredMethods()) {
      Subscribe subscribeAnnotation = method.getAnnotation(Subscribe.class);
      if (subscribeAnnotation == null) {
        continue;
      }

      Class<?> eventType = extractEventType(method, beanClass);
      SubscriberRegistration registration =
          createRegistration(beanInstance, method, eventType, subscribeAnnotation);
      register(registration);
    }
  }

  private Class<?> extractEventType(Method method, Class<?> beanClass) {
    Class<?>[] parameterTypes = method.getParameterTypes();
    if (parameterTypes.length < 1 || parameterTypes.length > 2) {
      throw new SystemException(
          SystemErrorCode.ILLEGAL_STATE,
          "@Subscribe handler must have 1 or 2 parameters: "
              + beanClass.getName()
              + "."
              + method.getName());
    }
    return parameterTypes[0];
  }

  private SubscriberRegistration createRegistration(
      Object beanInstance, Method method, Class<?> eventType, Subscribe subscribeAnnotation) {
    return new SubscriberRegistration(
        beanInstance,
        method,
        eventType,
        subscribeAnnotation.exec(),
        subscribeAnnotation.priority());
  }

  @Override
  public void afterSingletonsInstantiated() {

    if (applicationContext != null) {
      scanAndRegister();
    }

    freezeSubscribers();

    validateSubscribers();

    logNoAnnotationEventInfo();
  }

  @SuppressWarnings("PMD.UseConcurrentHashMap")
  private void freezeSubscribers() {
    Map<Class<?>, List<SubscriberRegistration>> frozen = new LinkedHashMap<>();
    for (Map.Entry<Class<?>, List<SubscriberRegistration>> entry :
        subscribersByEventType.entrySet()) {
      frozen.put(entry.getKey(), List.copyOf(entry.getValue()));
    }
    this.subscribersByEventType = Collections.unmodifiableMap(frozen);
  }

  private void logNoAnnotationEventInfo() {
    List<String> noAnnotationEvents = new ArrayList<>();

    for (Map.Entry<Class<?>, List<SubscriberRegistration>> entry :
        subscribersByEventType.entrySet()) {
      Class<?> eventType = entry.getKey();
      List<SubscriberRegistration> subscribers = entry.getValue();

      DomainEvent domainEventAnnotation = eventType.getAnnotation(DomainEvent.class);
      if (domainEventAnnotation == null && !subscribers.isEmpty()) {
        noAnnotationEvents.add(eventType.getName());
      }
    }

    if (!noAnnotationEvents.isEmpty()) {
      log.info(
          "EventHub: the following event types have no @DomainEvent annotation, falling back to default semantics (MULTICAST / IN_PROCESS / SOLE): {}",
          noAnnotationEvents);
    }
  }

  private void validateSubscribers() {

    for (Map.Entry<Class<?>, List<SubscriberRegistration>> entry :
        subscribersByEventType.entrySet()) {
      Class<?> eventType = entry.getKey();
      List<SubscriberRegistration> subscribers = entry.getValue();

      DomainEventDef def = resolveDomainEventDef(eventType);
      if (def == null) {

        continue;
      }

      if (def.cast() != EventCast.UNICAST) {
        continue;
      }

      validateUnicastSubscribers(eventType, subscribers, def);
    }
  }

  private void validateUnicastSubscribers(
      Class<?> eventType, List<SubscriberRegistration> subscribers, DomainEventDef def) {
    UnicastStrategy unicastStrategy = def.unicast();

    if (unicastStrategy == UnicastStrategy.SOLE) {
      if (subscribers.size() != 1) {
        throw new SystemException(
            SystemErrorCode.ILLEGAL_STATE,
            "UNICAST SOLE event requires exactly one subscriber, actual: "
                + subscribers.size()
                + ", event type: "
                + eventType.getName());
      }
      return;
    }

    if (unicastStrategy == UnicastStrategy.PRIORITY) {
      Set<Integer> uniquePriorities = new HashSet<>();
      for (SubscriberRegistration subscriber : subscribers) {
        if (!uniquePriorities.add(subscriber.priority())) {
          throw new SystemException(
              SystemErrorCode.ILLEGAL_STATE,
              "UNICAST PRIORITY event has subscribers with duplicate priority, event type: "
                  + eventType.getName());
        }
      }
    }
  }

  private DomainEventDef resolveDomainEventDef(Class<?> eventType) {

    if (domainEventDefResolver != null) {
      String key = extractEventKey(eventType);
      if (key != null) {
        return domainEventDefResolver.apply(key);
      }
    }

    DomainEvent domainEventAnnotation = eventType.getAnnotation(DomainEvent.class);
    if (domainEventAnnotation != null) {
      return new DomainEventDef(
          domainEventAnnotation.key(),
          domainEventAnnotation.scope(),
          domainEventAnnotation.cast(),
          domainEventAnnotation.unicast(),
          domainEventAnnotation.durable(),
          domainEventAnnotation.afterCommit());
    }

    return null;
  }

  private String extractEventKey(Class<?> eventType) {
    DomainEvent domainEventAnnotation = eventType.getAnnotation(DomainEvent.class);
    if (domainEventAnnotation != null) {
      return domainEventAnnotation.key();
    }

    return eventType.getSimpleName();
  }
}
