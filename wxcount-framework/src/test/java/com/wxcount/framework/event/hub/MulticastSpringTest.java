/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@DisplayName("MULTICAST dispatch via Spring publishEvent integration tests")
class MulticastSpringTest {

  @DomainEvent(key = "test.multicast", scope = EventScope.IN_PROCESS, cast = EventCast.MULTICAST)
  record TestMulticastEvent(String data) {}

  @DomainEvent(
      key = "test.unicast",
      scope = EventScope.IN_PROCESS,
      cast = EventCast.UNICAST,
      unicast = UnicastStrategy.SOLE)
  record TestUnicastEvent(String data) {}

  @Configuration
  static class TestConfig {

    @Bean
    public SubscriberRegistry subscriberRegistry() {
      return new SubscriberRegistry();
    }

    @Bean
    public UnicastSelector unicastSelector() {
      return new SoleSelector();
    }

    @Bean
    public TestEventListener testEventListener() {
      return new TestEventListener();
    }
  }

  static class TestEventListener {
    private final AtomicBoolean multicastCalled = new AtomicBoolean(false);
    private final AtomicReference<String> receivedData = new AtomicReference<>();

    @EventListener
    public void onMulticastEvent(TestMulticastEvent event) {
      multicastCalled.set(true);
      receivedData.set(event.data());
    }

    boolean wasMulticastCalled() {
      return multicastCalled.get();
    }

    String getReceivedData() {
      return receivedData.get();
    }
  }

  @Nested
  @DisplayName("MULTICAST dispatched via Spring publishEvent")
  class MulticastViaSpringPublishTests {

    @Test
    @DisplayName("MULTICAST events should be published via the Spring publisher")
    void multicastEventShouldPublishViaSpringPublisher() {

      var callCount = new AtomicInteger(0);
      var capturedEvents = new java.util.ArrayList<Object>();

      var springPublisher =
          new ApplicationEventPublisher() {
            @Override
            public void publishEvent(Object event) {
              callCount.incrementAndGet();
              capturedEvents.add(event);
            }
          };

      var registry = new SubscriberRegistry();
      var unicastSelector = new SoleSelector();
      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("test-data");
      var def =
          new DomainEventDef(
              "test.multicast",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      assertThat(callCount.get()).isEqualTo(1);
      assertThat(capturedEvents).containsExactly(event);
    }

    @Test
    @DisplayName("UNICAST events should not be published via the Spring publisher")
    void unicastEventShouldNotPublishViaSpringPublisher() throws Exception {

      var callCount = new AtomicInteger(0);

      var springPublisher =
          new ApplicationEventPublisher() {
            @Override
            public void publishEvent(Object event) {
              callCount.incrementAndGet();
            }
          };

      var registry = new SubscriberRegistry();
      var unicastSelector = new SoleSelector();

      var subscriber =
          new Object() {
            @Subscribe(exec = ExecMode.SYNC)
            public void onEvent(TestUnicastEvent event) {}
          };

      var method = subscriber.getClass().getDeclaredMethod("onEvent", TestUnicastEvent.class);
      var registration =
          new SubscriberRegistration(subscriber, method, TestUnicastEvent.class, ExecMode.SYNC, 0);
      registry.register(registration);

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestUnicastEvent("unicast-test");
      var def =
          new DomainEventDef(
              "test.unicast",
              EventScope.IN_PROCESS,
              EventCast.UNICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      assertThat(callCount.get()).isEqualTo(0);
    }
  }

  @Nested
  @DisplayName("@EventListener receives MULTICAST events with zero changes")
  class EventListenerIntegrationTests {

    @Test
    @DisplayName("Existing @EventListener beans can receive MULTICAST events")
    void existingEventListenerShouldReceiveMulticastEvent() {

      var contextRunner =
          new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(TestConfig.class));

      contextRunner.run(
          ctx -> {

            var springPublisher = (org.springframework.context.ApplicationEventPublisher) ctx;
            var listener = ctx.getBean(TestEventListener.class);

            var registry = new SubscriberRegistry();
            var unicastSelector = new SoleSelector();
            var dispatchEngine =
                new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

            var event = new TestMulticastEvent("hello-from-event-listener");
            var def =
                new DomainEventDef(
                    "test.multicast",
                    EventScope.IN_PROCESS,
                    EventCast.MULTICAST,
                    UnicastStrategy.SOLE,
                    false,
                    true);

            dispatchEngine.dispatch(event, def);

            assertThat(listener.wasMulticastCalled()).isTrue();
            assertThat(listener.getReceivedData()).isEqualTo("hello-from-event-listener");
          });
    }

    @Test
    @DisplayName("@EventListener and @Subscribe both receive MULTICAST events")
    void bothEventListenerAndSubscribeShouldReceiveMulticastEvent() throws Exception {

      var subscribeCalled = new AtomicBoolean(false);
      var receivedData = new AtomicReference<String>();

      var contextRunner =
          new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(TestConfig.class));

      contextRunner.run(
          ctx -> {

            var springPublisher = (org.springframework.context.ApplicationEventPublisher) ctx;
            var listener = ctx.getBean(TestEventListener.class);

            var registry = new SubscriberRegistry();
            var unicastSelector = new SoleSelector();
            var dispatchEngine =
                new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

            var subscriber =
                new Object() {
                  @Subscribe(exec = ExecMode.SYNC)
                  public void onEvent(TestMulticastEvent event) {
                    subscribeCalled.set(true);
                    receivedData.set(event.data());
                  }
                };

            var method =
                subscriber.getClass().getDeclaredMethod("onEvent", TestMulticastEvent.class);
            registry.register(
                new SubscriberRegistration(
                    subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

            var event = new TestMulticastEvent("both-paths");
            var def =
                new DomainEventDef(
                    "test.multicast",
                    EventScope.IN_PROCESS,
                    EventCast.MULTICAST,
                    UnicastStrategy.SOLE,
                    false,
                    true);

            dispatchEngine.dispatch(event, def);

            assertThat(listener.wasMulticastCalled()).isTrue();
            assertThat(subscribeCalled.get()).isTrue();
            assertThat(receivedData.get()).isEqualTo("both-paths");
          });
    }
  }

  @Nested
  @DisplayName("@Subscribe handler receives MULTICAST events")
  class SubscribeHandlerTests {

    @Test
    @DisplayName("@Subscribe handler should receive MULTICAST events")
    void subscribeHandlerShouldReceiveMulticastEvent() throws Exception {

      var called = new AtomicBoolean(false);
      var receivedData = new AtomicReference<String>();

      var springPublisher = mock(ApplicationEventPublisher.class);

      var registry = new SubscriberRegistry();
      var unicastSelector = new SoleSelector();

      var subscriber =
          new Object() {
            @Subscribe(exec = ExecMode.SYNC)
            public void onEvent(TestMulticastEvent event) {
              called.set(true);
              receivedData.set(event.data());
            }
          };

      var method = subscriber.getClass().getDeclaredMethod("onEvent", TestMulticastEvent.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("subscribe-data");
      var def =
          new DomainEventDef(
              "test.multicast",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      assertThat(called).isTrue();
      assertThat(receivedData.get()).isEqualTo("subscribe-data");
    }

    @Test
    @DisplayName("Multiple @Subscribe handlers should all receive MULTICAST events")
    void multipleSubscribeHandlersShouldAllReceiveMulticastEvent() throws Exception {

      var firstCalled = new AtomicBoolean(false);
      var secondCalled = new AtomicBoolean(false);
      var callOrder = new java.util.ArrayList<String>();

      var springPublisher = mock(ApplicationEventPublisher.class);

      var registry = new SubscriberRegistry();
      var unicastSelector = new SoleSelector();

      var firstSubscriber =
          new Object() {
            @Subscribe(exec = ExecMode.SYNC)
            public void onEvent(TestMulticastEvent event) {
              firstCalled.set(true);
              callOrder.add("first");
            }
          };

      var secondSubscriber =
          new Object() {
            @Subscribe(exec = ExecMode.SYNC)
            public void onEvent(TestMulticastEvent event) {
              secondCalled.set(true);
              callOrder.add("second");
            }
          };

      var firstMethod =
          firstSubscriber.getClass().getDeclaredMethod("onEvent", TestMulticastEvent.class);
      registry.register(
          new SubscriberRegistration(
              firstSubscriber, firstMethod, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var secondMethod =
          secondSubscriber.getClass().getDeclaredMethod("onEvent", TestMulticastEvent.class);
      registry.register(
          new SubscriberRegistration(
              secondSubscriber, secondMethod, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("multiple-handlers");
      var def =
          new DomainEventDef(
              "test.multicast",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      assertThat(firstCalled).isTrue();
      assertThat(secondCalled).isTrue();
      assertThat(callOrder).containsExactly("first", "second");
    }
  }

  @Nested
  @DisplayName("afterCommit dispatch of MULTICAST events within a transaction")
  class AfterCommitMulticastTests {

    @Test
    @DisplayName(
        "publishWithAfterCommit within a transaction should register an afterCommit callback")
    void shouldRegisterAfterCommitCallbackForMulticastEvent() throws NoSuchMethodException {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = new SoleSelector();

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      TransactionSynchronizationManager.initSynchronization();

      var event = new TestMulticastEvent("after-commit-test");
      var def =
          new DomainEventDef(
              "test.multicast",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      var synchronizations = TransactionSynchronizationManager.getSynchronizations();
      assertThat(synchronizations).hasSize(1);

      for (TransactionSynchronization sync : synchronizations) {
        sync.afterCommit();
      }

      verify(springPublisher).publishEvent(event);

      TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    @DisplayName("MULTICAST events should not be dispatched on rollback")
    void shouldNotDispatchMulticastEventOnRollback() throws NoSuchMethodException {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = new SoleSelector();

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      TransactionSynchronizationManager.initSynchronization();

      var event = new TestMulticastEvent("rollback-test");
      var def =
          new DomainEventDef(
              "test.multicast",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      var synchronizations = TransactionSynchronizationManager.getSynchronizations();
      assertThat(synchronizations).hasSize(1);

      for (TransactionSynchronization sync : synchronizations) {
        sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
      }

      verify(springPublisher, never()).publishEvent(any());

      TransactionSynchronizationManager.clearSynchronization();
    }
  }

}
