/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import com.wxcount.common.json.JacksonHelper;
import com.wxcount.common.misc.NanoIdGenerator;
import com.wxcount.framework.event.hub.transport.TransportBindings;
import com.wxcount.framework.event.hub.transport.TransportPublisher;
import com.wxcount.framework.tenant.TenantContext;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
public class DefaultDispatchEngine implements DispatchEngine {

  private static final String METRIC_HANDLER_INVOKE_COUNT = "eventhub.handler.invoke.count";

  private final ApplicationEventPublisher springPublisher;
  private final SubscriberRegistry registry;
  private final UnicastSelector unicastSelector;
  private final int maxChainDepth;
  private final ThreadLocal<Integer> chainDepth = ThreadLocal.withInitial(() -> 0);
  private final MeterRegistry meterRegistry;
  private final Executor taskExecutor;
  private final TransportBindings transportBindings;
  private final TenantContext tenantContext;

  public DefaultDispatchEngine(
      ApplicationEventPublisher springPublisher,
      SubscriberRegistry registry,
      UnicastSelector unicastSelector,
      int maxChainDepth) {
    this(
        springPublisher,
        registry,
        unicastSelector,
        maxChainDepth,
        new SimpleMeterRegistry(),
        ForkJoinPool.commonPool(),
        TransportBindings.none(),
        null);
  }

  public DefaultDispatchEngine(
      ApplicationEventPublisher springPublisher,
      SubscriberRegistry registry,
      UnicastSelector unicastSelector,
      int maxChainDepth,
      MeterRegistry meterRegistry) {
    this(
        springPublisher,
        registry,
        unicastSelector,
        maxChainDepth,
        meterRegistry,
        ForkJoinPool.commonPool(),
        TransportBindings.none(),
        null);
  }

  public DefaultDispatchEngine(
      ApplicationEventPublisher springPublisher,
      SubscriberRegistry registry,
      UnicastSelector unicastSelector,
      int maxChainDepth,
      MeterRegistry meterRegistry,
      Executor taskExecutor) {
    this(
        springPublisher,
        registry,
        unicastSelector,
        maxChainDepth,
        meterRegistry,
        taskExecutor,
        TransportBindings.none(),
        null);
  }

  public DefaultDispatchEngine(
      ApplicationEventPublisher springPublisher,
      SubscriberRegistry registry,
      UnicastSelector unicastSelector,
      int maxChainDepth,
      MeterRegistry meterRegistry,
      Executor taskExecutor,
      TransportBindings transportBindings,
      TenantContext tenantContext) {
    this.springPublisher = springPublisher;
    this.registry = registry;
    this.unicastSelector = unicastSelector;
    this.maxChainDepth = maxChainDepth;
    this.meterRegistry = meterRegistry;
    this.taskExecutor = taskExecutor;
    this.transportBindings = transportBindings;
    this.tenantContext = tenantContext;
  }

  @Override
  public void dispatch(Object event, DomainEventDef def) {
    int currentDepth = chainDepth.get();
    chainDepth.set(currentDepth + 1);
    try {
      dispatch(event, def, currentDepth + 1);
    } finally {
      chainDepth.set(currentDepth);
    }
  }

  @Override
  public void dispatch(Object event, DomainEventDef def, int depth) {

    if (depth > maxChainDepth) {
      throw new EventHubException(
          EventHubErrorCode.EVENT_CHAIN_TOO_DEEP, "event chain too deep: " + depth);
    }

    if (def.durable()) {
      throw new EventHubException(
          EventHubErrorCode.EVENT_NOT_IMPLEMENTED,
          "durable not implemented in v1: do not declare durable=true (event key="
              + def.key()
              + ")");
    }

    if (def.scope() == EventScope.CROSS_PROCESS) {
      Optional<TransportPublisher> transport = transportBindings.publisher();
      if (transport.isEmpty()) {
        throw new EventHubException(
            EventHubErrorCode.EVENT_NOT_IMPLEMENTED,
            "cross-process transport not configured: assemble a transport implementation"
                + " (e.g. rabbitmq) before declaring scope=CROSS_PROCESS (event key="
                + def.key()
                + ")");
      }
      EventEnvelope envelope = toEnvelope(event, def);
      if (log.isDebugEnabled()) {
        log.debug(
            "[event-hub] cross-process route to transport: type={}, tenant={}, eventId={}",
            envelope.type(),
            envelope.tenant(),
            envelope.eventId());
      }
      transport.get().publish(envelope);
      return;
    }

    dispatchLocally(event, def, depth);
  }

  private EventEnvelope toEnvelope(Object event, DomainEventDef def) {
    if (tenantContext == null) {
      throw new SystemException(
          SystemErrorCode.ILLEGAL_STATE,
          "cross-process routing requires an assembled TenantContext bean, none found (event key="
              + def.key()
              + ")");
    }
    return new EventEnvelope(
        NanoIdGenerator.next(),
        def.key(),
        tenantContext.getCurrentTenantCode(),
        Instant.now(),
        JacksonHelper.DEFAULT.objectMapper().valueToTree(event));
  }

  private void dispatchLocally(Object event, DomainEventDef def, int depth) {
    if (def.cast() == EventCast.MULTICAST) {

      springPublisher.publishEvent(event);
      invokeSubscribers(event, depth);
    } else {

      List<SubscriberRegistration> subscribers = registry.subscribersOf(event.getClass());
      if (!subscribers.isEmpty()) {
        SubscriberRegistration chosen = unicastSelector.select(subscribers, def);
        safeInvokeSubscriber(chosen, event, depth);
      }
    }
  }

  private void invokeSubscribers(Object event, int depth) {
    List<SubscriberRegistration> subscribers = registry.subscribersOf(event.getClass());
    for (SubscriberRegistration subscriber : subscribers) {
      if (subscriber.execMode() == ExecMode.ASYNC) {

        safeInvokeSubscriberAsync(subscriber, event, depth);
      } else {

        safeInvokeSubscriber(subscriber, event, depth);
      }
    }
  }

  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  private void safeInvokeSubscriber(SubscriberRegistration subscriber, Object event, int depth) {
    try {
      subscriber.invoke(event, getEventDef(event), depth);
    } catch (Exception e) {
      log.error("EventHub handler exception: event={}, handler={}", event, subscriber, e);
      meterRegistry.counter(METRIC_HANDLER_INVOKE_COUNT, "outcome", "error").increment();

    }
  }

  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  private void safeInvokeSubscriberAsync(
      SubscriberRegistration subscriber, Object event, int depth) {
    taskExecutor.execute(
        () -> {
          int outerDepth = chainDepth.get();
          chainDepth.set(depth);
          try {
            subscriber.invoke(event, getEventDef(event), depth);
          } catch (Exception e) {
            log.error(
                "EventHub async handler exception: event={}, handler={}", event, subscriber, e);
            meterRegistry.counter(METRIC_HANDLER_INVOKE_COUNT, "outcome", "error").increment();
          } finally {
            chainDepth.set(outerDepth);
          }
        });
  }

  private DomainEventDef getEventDef(Object event) {
    DomainEvent domainEvent = event.getClass().getAnnotation(DomainEvent.class);
    if (domainEvent != null) {
      return new DomainEventDef(
          domainEvent.key(),
          domainEvent.scope(),
          domainEvent.cast(),
          domainEvent.unicast(),
          domainEvent.durable(),
          domainEvent.afterCommit());
    }

    return DomainEventDef.defaultFor(event.getClass());
  }

  @Override
  public void publishWithAfterCommit(Object event, DomainEventDef def) {
    int currentDepth = chainDepth.get();

    if (!TransactionSynchronizationManager.isSynchronizationActive()) {

      chainDepth.set(currentDepth + 1);
      try {
        dispatch(event, def, currentDepth + 1);
      } finally {
        chainDepth.set(currentDepth);
      }
      return;
    }

    int capturedDepth = currentDepth + 1;
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {

            chainDepth.set(capturedDepth);
            try {
              dispatch(event, def, capturedDepth);
            } finally {
              chainDepth.set(currentDepth);
            }
          }

          @Override
          @SuppressWarnings(
              "PMD.UncommentedEmptyMethodBody")
          public void afterCompletion(int status) {

          }
        });
  }

  @Override
  public int currentChainDepth() {
    return chainDepth.get();
  }

  void setChainDepthForTesting(int depth) {
    chainDepth.set(depth);
  }
}
