/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import com.wxcount.framework.event.hub.transport.TransportBindings;
import com.wxcount.framework.event.hub.transport.TransportPublisher;
import com.wxcount.framework.tenant.TenantContext;
import com.wxcount.framework.tenant.TenantContextNotSetException;
import com.wxcount.framework.tenant.ThreadLocalTenantContext;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

@DisplayName("CROSS_PROCESS transport routing tests")
class CrossProcessTransportRoutingTest {

  private static final String TENANT_CODE = "guolian";

  private final ThreadLocalTenantContext tenantContext = new ThreadLocalTenantContext();

  @AfterEach
  void clearTenantContext() {
    tenantContext.clear();
  }

  @DomainEvent(key = "test.cross", scope = EventScope.CROSS_PROCESS, cast = EventCast.MULTICAST)
  record TestCrossProcessEvent(String data) {}

  @DomainEvent(key = "test.local", scope = EventScope.IN_PROCESS, cast = EventCast.MULTICAST)
  record TestLocalProcessEvent(String data) {}

  static class RecordingSubscriber {
    private final AtomicBoolean called = new AtomicBoolean(false);

    @Subscribe(exec = ExecMode.SYNC)
    public void onEvent(Object event) {
      called.set(true);
    }

    boolean wasCalled() {
      return called.get();
    }
  }

  static class RecordingTransportPublisher implements TransportPublisher {
    private final List<EventEnvelope> published = new CopyOnWriteArrayList<>();

    @Override
    public void publish(EventEnvelope evt) {
      published.add(evt);
    }

    List<EventEnvelope> published() {
      return published;
    }
  }

  private static void registerSubscriber(
      SubscriberRegistry registry, RecordingSubscriber subscriber, Class<?> eventType)
      throws NoSuchMethodException {
    var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
    registry.register(new SubscriberRegistration(subscriber, method, eventType, ExecMode.SYNC, 0));
  }

  private static DefaultDispatchEngine newEngine(
      SubscriberRegistry registry, TransportBindings bindings, TenantContext tenantContext) {
    return new DefaultDispatchEngine(
        mock(ApplicationEventPublisher.class),
        registry,
        mock(UnicastSelector.class),
        8,
        new SimpleMeterRegistry(),
        ForkJoinPool.commonPool(),
        bindings,
        tenantContext);
  }

  private static DomainEventDef crossProcessDef() {
    return new DomainEventDef(
        "test.cross",
        EventScope.CROSS_PROCESS,
        EventCast.MULTICAST,
        UnicastStrategy.SOLE,
        false,
        true);
  }

  @Test
  @DisplayName(
      "CROSS_PROCESS with a transport publisher should route to publish and skip in-process dispatch")
  void crossProcessWithTransport_routesToPublisherAndSkipsLocalDispatch()
      throws NoSuchMethodException {

    var springPublisher = mock(ApplicationEventPublisher.class);
    var registry = new SubscriberRegistry();
    var subscriber = new RecordingSubscriber();
    registerSubscriber(registry, subscriber, TestCrossProcessEvent.class);
    var transport = new RecordingTransportPublisher();
    tenantContext.setCurrentTenantCode(TENANT_CODE);
    var engine = newEngine(registry, new TransportBindings(transport, null), tenantContext);

    var event = new TestCrossProcessEvent("hello");
    engine.dispatch(event, crossProcessDef());

    assertThat(transport.published()).hasSize(1);
    var envelope = transport.published().getFirst();
    assertThat(envelope.eventId()).hasSize(21).doesNotContain(" ");
    assertThat(envelope.type()).isEqualTo("test.cross");
    assertThat(envelope.tenant()).isEqualTo(TENANT_CODE);
    assertThat(envelope.occurredAt()).isNotNull();
    assertThat(envelope.payload().get("data").asString()).isEqualTo("hello");

    assertThat(subscriber.wasCalled()).isFalse();
    verifyNoInteractions(springPublisher);
  }

  @Test
  @DisplayName("IN_PROCESS events must not touch the transport publisher")
  void inProcessEvent_neverRoutesToTransport() throws NoSuchMethodException {

    var registry = new SubscriberRegistry();
    var subscriber = new RecordingSubscriber();
    registerSubscriber(registry, subscriber, TestLocalProcessEvent.class);
    var transport = new RecordingTransportPublisher();
    tenantContext.setCurrentTenantCode(TENANT_CODE);
    var engine = newEngine(registry, new TransportBindings(transport, null), tenantContext);

    var def =
        new DomainEventDef(
            "test.local",
            EventScope.IN_PROCESS,
            EventCast.MULTICAST,
            UnicastStrategy.SOLE,
            false,
            true);
    engine.dispatch(new TestLocalProcessEvent("local"), def);

    assertThat(subscriber.wasCalled()).isTrue();
    assertThat(transport.published()).isEmpty();
  }

  @Test
  @DisplayName(
      "CROSS_PROCESS routing logs route decision at DEBUG level (type/tenant/eventId observability contract)")
  void crossProcessWithTransport_logsRouteDecisionAtDebug() {

    Logger logger = (Logger) LoggerFactory.getLogger(DefaultDispatchEngine.class);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    Level originalLevel = logger.getLevel();
    logger.setLevel(Level.DEBUG);
    try {
      var registry = new SubscriberRegistry();
      var transport = new RecordingTransportPublisher();
      tenantContext.setCurrentTenantCode(TENANT_CODE);
      var engine = newEngine(registry, new TransportBindings(transport, null), tenantContext);

      engine.dispatch(new TestCrossProcessEvent("hello"), crossProcessDef());

      assertThat(transport.published()).hasSize(1);
      var envelope = transport.published().getFirst();
      assertThat(appender.list)
          .anySatisfy(
              event -> {
                assertThat(event.getLevel()).isEqualTo(Level.DEBUG);
                assertThat(event.getFormattedMessage())
                    .contains("cross-process route to transport")
                    .contains(envelope.type())
                    .contains(envelope.tenant())
                    .contains(envelope.eventId());
              });
    } finally {
      logger.detachAppender(appender);
      logger.setLevel(originalLevel);
    }
  }

  @Test
  @DisplayName("CROSS_PROCESS without an assembled TenantContext bean should fail fast")
  void crossProcessWithoutTenantContextBean_failsFast() {

    var engine =
        newEngine(
            new SubscriberRegistry(),
            new TransportBindings(new RecordingTransportPublisher(), null),
            null);

    assertThatThrownBy(() -> engine.dispatch(new TestCrossProcessEvent("x"), crossProcessDef()))
        .isInstanceOf(SystemException.class)
        .satisfies(
            e ->
                assertThat(((SystemException) e).getErrorCode())
                    .isEqualTo(SystemErrorCode.ILLEGAL_STATE))
        .hasMessageContaining("TenantContext");
  }

  @Test
  @DisplayName(
      "CROSS_PROCESS with tenant context not set should propagate TenantContextNotSetException")
  void crossProcessWithTenantContextNotSet_propagates() {

    var engine =
        newEngine(
            new SubscriberRegistry(),
            new TransportBindings(new RecordingTransportPublisher(), null),
            tenantContext);

    assertThatThrownBy(() -> engine.dispatch(new TestCrossProcessEvent("x"), crossProcessDef()))
        .isInstanceOf(TenantContextNotSetException.class);
  }

  @Test
  @DisplayName("transport bindings should expose assembled endpoints as optionals")
  void bindingsExposeEndpointsAsOptionals() {
    var transport = new RecordingTransportPublisher();
    var withTransport = new TransportBindings(transport, null);
    assertThat(withTransport.publisher()).contains(transport);
    assertThat(withTransport.subscriber()).isEmpty();

    assertThat(TransportBindings.none().publisher()).isEmpty();
    assertThat(TransportBindings.none().subscriber()).isEmpty();
  }
}
